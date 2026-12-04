package com.musicplayer.client.audio;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Walks the MPEG audio frames of an .mp3 without decoding them: exact duration,
 * frame offsets for seeking, and the first audio byte after any ID3 tag.
 *
 * <p>An MP3 header carries no length, and guessing from the bitrate is wrong for
 * variable bitrate files, so the frames are counted instead.
 */
public final class Mp3Info {
	private static final int[] BITRATES_MPEG1 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0};
	private static final int[] BITRATES_MPEG2 = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0};
	private static final int[] RATES_MPEG1 = {44100, 48000, 32000, 0};
	private static final int[] RATES_MPEG2 = {22050, 24000, 16000, 0};
	private static final int[] RATES_MPEG25 = {11025, 12000, 8000, 0};
	private static final int MAX_FRAMES = 400_000;

	public static final Mp3Info EMPTY = new Mp3Info(new long[0], -1L, 2, 44100.0F, 1152, 0L);

	private final long[] offsets;
	private final long totalSamples;
	private final int channels;
	private final float sampleRate;
	private final int samplesPerFrame;
	private final long firstAudioByte;

	private Mp3Info(long[] offsets, long totalSamples, int channels, float sampleRate, int samplesPerFrame,
			long firstAudioByte) {
		this.offsets = offsets;
		this.totalSamples = totalSamples;
		this.channels = channels;
		this.sampleRate = sampleRate;
		this.samplesPerFrame = samplesPerFrame;
		this.firstAudioByte = firstAudioByte;
	}

	public static Mp3Info scan(TrackSource source) {
		long[] offsets = new long[MAX_FRAMES];
		int count = 0;
		long position = 0L;
		long samples = 0L;
		float rate = 44100.0F;
		int perFrameSamples = 1152;
		int channels = 2;
		long firstAudioByte = 0L;
		long xingSamples = -1L;

		try (InputStream raw = source.open()) {
			BufferedInputStream buffered = new BufferedInputStream(raw, 65536);
			byte[] start = readFully(buffered, 10);
			InputStream input = buffered;

			if (start.length == 10 && start[0] == 'I' && start[1] == 'D' && start[2] == '3') {
				int tagSize = syncSafe(start, 6);
				boolean footer = (start[5] & 0x10) != 0;
				long skip = tagSize + (footer ? 10L : 0L);
				skipFully(input, skip);
				position = 10L + skip;
			} else {
				// Not an ID3 tag: replay the bytes already read and start at zero.
				input = new SequenceInputStream(new ByteArrayInputStream(start), buffered);
			}

			while (count < MAX_FRAMES) {
				byte[] header = readFully(input, 4);

				if (header.length < 4) {
					break;
				}

				int version = (header[1] >> 3) & 0x03;
				int layer = (header[1] >> 1) & 0x03;
				int bitrateIndex = (header[2] >> 4) & 0x0F;
				int rateIndex = (header[2] >> 2) & 0x03;
				int padding = (header[2] >> 1) & 0x01;
				int mode = (header[3] >> 6) & 0x03;
				boolean sync = (header[0] & 0xFF) == 0xFF && (header[1] & 0xE0) == 0xE0;

				// Layer III only; an .mp3 file is Layer III by definition.
				if (!sync || version == 1 || layer != 1 || bitrateIndex == 0 || bitrateIndex == 15 || rateIndex == 3) {
					skipFully(input, 1);
					position++;
					continue;
				}

				boolean mpeg1 = version == 3;
				int bitrate = (mpeg1 ? BITRATES_MPEG1 : BITRATES_MPEG2)[bitrateIndex];
				int[] rates = version == 3 ? RATES_MPEG1 : version == 2 ? RATES_MPEG2 : RATES_MPEG25;
				int sampleRate = rates[rateIndex];
				int perFrame = mpeg1 ? 1152 : 576;
				int frameSize = (perFrame / 8) * bitrate * 1000 / sampleRate + padding;

				if (frameSize < 8) {
					skipFully(input, 1);
					position++;
					continue;
				}

				boolean mono = mode == 3;

				if (count == 0) {
					rate = sampleRate;
					perFrameSamples = perFrame;
					channels = mono ? 1 : 2;
					firstAudioByte = position;
					offsets[count++] = position;
					samples += perFrame;
					// Read the rest of the first frame once, both for the Xing tag and to
					// stay aligned with the next frame header.
					byte[] rest = readFully(input, Math.max(0, frameSize - 4));
					xingSamples = readXing(rest, mpeg1, mono, perFrame);
					position += frameSize;
					continue;
				}

				offsets[count++] = position;
				samples += perFrame;
				skipFully(input, frameSize - 4);
				position += frameSize;
			}
		} catch (Exception ignored) {
			// A broken file still plays through the plain decoder.
		}

		if (count == 0) {
			return EMPTY;
		}

		return new Mp3Info(Arrays.copyOf(offsets, count), xingSamples > 0L ? xingSamples : samples, channels, rate,
				perFrameSamples, firstAudioByte);
	}

	/** Reads a Xing/Info frame count from inside the first frame, if it has one. */
	private static long readXing(byte[] rest, boolean mpeg1, boolean mono, int perFrame) {
		int sideInfo = mpeg1 ? (mono ? 17 : 32) : (mono ? 9 : 17);

		if (rest.length < sideInfo + 12) {
			return -1L;
		}

		String tag = new String(rest, sideInfo, 4, StandardCharsets.ISO_8859_1);

		if (!tag.equals("Xing") && !tag.equals("Info")) {
			return -1L;
		}

		int flags = beInt(rest, sideInfo + 4);

		if ((flags & 1) == 0) {
			return -1L;
		}

		int frames = beInt(rest, sideInfo + 8);
		return frames > 0 ? (long) frames * perFrame : -1L;
	}

	private static int syncSafe(byte[] data, int offset) {
		return ((data[offset] & 0x7F) << 21) | ((data[offset + 1] & 0x7F) << 14) | ((data[offset + 2] & 0x7F) << 7)
				| (data[offset + 3] & 0x7F);
	}

	private static int beInt(byte[] data, int offset) {
		if (offset + 4 > data.length) {
			return 0;
		}

		return ((data[offset] & 0xFF) << 24) | ((data[offset + 1] & 0xFF) << 16) | ((data[offset + 2] & 0xFF) << 8)
				| (data[offset + 3] & 0xFF);
	}

	private static byte[] readFully(InputStream input, int count) throws IOException {
		byte[] buffer = new byte[count];
		int total = 0;

		while (total < count) {
			int read = input.read(buffer, total, count - total);

			if (read <= 0) {
				break;
			}

			total += read;
		}

		return total == count ? buffer : Arrays.copyOf(buffer, total);
	}

	private static void skipFully(InputStream input, long count) throws IOException {
		long remaining = count;

		while (remaining > 0L) {
			long skipped = input.skip(remaining);

			if (skipped <= 0L) {
				if (input.read() < 0) {
					return;
				}

				remaining--;
			} else {
				remaining -= skipped;
			}
		}
	}

	/** True when the file has a usable frame index. */
	public boolean isUsable() {
		return offsets.length > 0;
	}

	public float sampleRate() {
		return sampleRate;
	}

	public int channels() {
		return channels;
	}

	public int samplesPerFrame() {
		return samplesPerFrame;
	}

	/** Exact length in samples, or -1 when unknown. */
	public long totalSamples() {
		return totalSamples > 0L ? totalSamples : -1L;
	}

	public long firstAudioByte() {
		return firstAudioByte;
	}

	/** Byte offset of the frame holding the given sample, for fast seeking. */
	public long offsetForSample(long sample) {
		if (offsets.length == 0) {
			return firstAudioByte;
		}

		long index = sample / Math.max(1, samplesPerFrame);
		return offsets[(int) Math.max(0L, Math.min(offsets.length - 1L, index))];
	}

	/** Sample position at the start of the frame containing the given byte offset. */
	public long sampleForOffset(long offset) {
		int found = 0;

		for (int index = 0; index < offsets.length; index++) {
			if (offsets[index] <= offset) {
				found = index;
			} else {
				break;
			}
		}

		return (long) found * Math.max(1, samplesPerFrame);
	}
}
