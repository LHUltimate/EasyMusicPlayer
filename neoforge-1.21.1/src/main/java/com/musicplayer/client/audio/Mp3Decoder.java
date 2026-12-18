package com.musicplayer.client.audio;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.sound.sampled.AudioFormat;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

/** Streams .mp3 files with the bundled pure-Java MP3 decoder. */
public final class Mp3Decoder implements TrackDecoder {
	private final TrackSource source;
	private final Mp3Info info;
	private final AudioFormat format;
	private final int channels;
	private final long totalFrames;
	private Bitstream bitstream;
	private Decoder decoder = new Decoder();
	private short[] buffer = new short[0];
	private int bufferPosition;
	private int bufferLength;
	private boolean ended;

	public Mp3Decoder(TrackSource source, long byteLength) throws Exception {
		this.source = source;
		this.info = Mp3Info.scan(source);
		this.bitstream = openBitstream(this.info.firstAudioByte());

		Header header = bitstream.readFrame();

		if (header == null) {
			throw new IllegalArgumentException("Not an MP3 file");
		}

		int detectedChannels = Math.max(1, info.channels());
		float detectedRate = info.sampleRate() > 0 ? info.sampleRate() : 44100.0F;
		SampleBuffer first = (SampleBuffer) decoder.decodeFrame(header, bitstream);
		bitstream.closeFrame();

		if (first != null) {
			detectedChannels = Math.max(1, first.getChannelCount());

			if (first.getSampleFrequency() > 0) {
				detectedRate = first.getSampleFrequency();
			}

			this.buffer = first.getBuffer().clone();
			this.bufferLength = Math.min(this.buffer.length, first.getBufferLength() * detectedChannels);
		}

		this.channels = detectedChannels;
		this.format = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, detectedRate, 16, detectedChannels,
				detectedChannels * 2, detectedRate, false);

		if (info.isUsable() && info.totalSamples() > 0L) {
			this.totalFrames = info.totalSamples();
		} else {
			// Last resort: a bitrate estimate, corrected when the decoder reaches the end.
			int bitrate = header.bitrate();
			this.totalFrames = byteLength > 0L && bitrate > 0
					? (long) ((byteLength - info.firstAudioByte()) * 8.0D / (double) bitrate * (double) detectedRate)
					: -1L;
		}
	}

	@Override
	public AudioFormat format() {
		return format;
	}

	@Override
	public long totalFrames() {
		return totalFrames;
	}

	@Override
	public int read(float[] out) {
		int written = 0;

		while (written < out.length) {
			if (bufferPosition < bufferLength) {
				int copy = Math.min(out.length - written, bufferLength - bufferPosition);

				for (int index = 0; index < copy; index++) {
					out[written++] = buffer[bufferPosition++] / 32768.0F;
				}

				continue;
			}

			if (ended) {
				break;
			}

			if (!fill()) {
				ended = true;
				break;
			}
		}

		return written == 0 ? -1 : written;
	}

	/**
	 * Jumps straight to the frame that holds the target sample instead of decoding
	 * everything before it, so a seek in a long file is instant. The jump is only kept
	 * when a real frame comes back: landing between frames used to look like the end of
	 * the song, which the player read as "skip to the next track".
	 */
	@Override
	public long skipFrames(long frames) throws Exception {
		if (frames <= 0L) {
			return 0L;
		}

		if (info.isUsable()) {
			long offset = info.offsetForSample(frames);
			long sample = info.sampleForOffset(offset);

			restart(offset);

			if (fill()) {
				long rest = frames - sample;
				return rest > 0L ? sample + skipSequential(rest) : sample;
			}
		}

		return restartAndSkip(frames);
	}

	/** Decodes straight through from the first audio frame, for when a jump misses. */
	private long restartAndSkip(long frames) throws Exception {
		restart(info.isUsable() ? info.firstAudioByte() : 0L);
		return skipSequential(frames);
	}

	private void restart(long byteOffset) throws Exception {
		closeBitstream();
		this.bitstream = openBitstream(byteOffset);
		this.decoder = new Decoder();
		this.ended = false;
		this.buffer = new short[0];
		this.bufferPosition = 0;
		this.bufferLength = 0;
	}

	private Bitstream openBitstream(long byteOffset) throws Exception {
		InputStream stream = source.open();

		if (byteOffset > 0L) {
			stream.skipNBytes(byteOffset);
		}

		return new Bitstream(new BufferedInputStream(stream, 65536));
	}

	private boolean fill() {
		try {
			Header header = bitstream.readFrame();

			if (header == null) {
				return false;
			}

			SampleBuffer samples = (SampleBuffer) decoder.decodeFrame(header, bitstream);
			bitstream.closeFrame();

			if (samples == null) {
				return true;
			}

			short[] decoded = samples.getBuffer();
			buffer = decoded.clone();
			bufferPosition = 0;
			bufferLength = Math.min(buffer.length, samples.getBufferLength() * channels);
			return bufferLength > 0;
		} catch (Exception exception) {
			// A truncated frame mid-file should not kill the rest of the song.
			return false;
		}
	}

	@Override
	public void close() {
		closeBitstream();
	}

	private void closeBitstream() {
		try {
			if (bitstream != null) {
				bitstream.close();
			}
		} catch (Exception ignored) {
			// Nothing useful to do while tearing down.
		}
	}

	/** Kept for callers that only have a path. */
	public static Mp3Decoder ofPath(Path file) throws Exception {
		return new Mp3Decoder(() -> Files.newInputStream(file), Files.size(file));
	}
}
