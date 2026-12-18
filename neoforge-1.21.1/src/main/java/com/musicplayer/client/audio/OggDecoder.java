package com.musicplayer.client.audio;

import java.io.IOException;
import java.io.InputStream;

import javax.sound.sampled.AudioFormat;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.client.sounds.JOrbisAudioStream;

/** Streams a Vorbis .ogg using the decoder the game already ships. */
public final class OggDecoder implements TrackDecoder {
	private final JOrbisAudioStream stream;
	private final AudioFormat format;
	private final float[] leftover = new float[16384];
	private final FloatArrayList sink = new FloatArrayList(4096);
	private final long totalFrames;
	private int leftoverLength;
	private boolean ended;

	public OggDecoder(TrackSource source) throws IOException {
		this.stream = new JOrbisAudioStream(source.open());
		this.format = normalise(stream.getFormat());
		this.totalFrames = readTotalFrames(source, Math.max(4000, Math.round(format.getSampleRate())));
	}

	private static AudioFormat normalise(AudioFormat source) {
		float rate = source.getSampleRate() > 0 ? source.getSampleRate() : 44100.0F;
		int channels = Math.max(1, source.getChannels());
		return new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, rate, 16, channels, channels * 2, rate, false);
	}

	/**
	 * Vorbis stores the sample position in every page, so the last page's granule
	 * gives the exact length without decoding the whole file.
	 */
	private static long readTotalFrames(TrackSource source, int frameRate) {
		byte[] window = new byte[131072];
		byte[] chunk = new byte[16384];
		int length = 0;

		try (InputStream input = source.open()) {
			int read;

			while ((read = input.read(chunk)) > 0) {
				if (length + read > window.length) {
					int keep = Math.min(length, 65536);
					System.arraycopy(window, length - keep, window, 0, keep);
					length = keep;
				}

				System.arraycopy(chunk, 0, window, length, read);
				length += read;
			}
		} catch (Exception ignored) {
			return -1L;
		}

		for (int position = length - 27; position >= 0; position--) {
			if (window[position] == 'O' && window[position + 1] == 'g' && window[position + 2] == 'g' && window[position + 3] == 'S') {
				long granule = 0L;

				for (int byteIndex = 7; byteIndex >= 0; byteIndex--) {
					granule = (granule << 8) | (window[position + 6 + byteIndex] & 0xFF);
				}

				if (granule > 0L && granule < (long) frameRate * 60L * 60L * 12L) {
					return granule;
				}
			}
		}

		return -1L;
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
		int stalls = 0;

		while (written < out.length) {
			if (leftoverLength > 0) {
				int copy = Math.min(out.length - written, leftoverLength);
				System.arraycopy(leftover, 0, out, written, copy);

				if (copy < leftoverLength) {
					System.arraycopy(leftover, copy, leftover, 0, leftoverLength - copy);
				}

				leftoverLength -= copy;
				written += copy;
				continue;
			}

			if (ended) {
				break;
			}

			sink.clear();
			boolean more;

			try {
				more = stream.readChunk(sink::add);
			} catch (IOException exception) {
				ended = true;
				break;
			}

			int size = sink.size();

			if (size > 0) {
				int copy = Math.min(out.length - written, size);

				for (int index = 0; index < copy; index++) {
					out[written + index] = sink.getFloat(index);
				}

				written += copy;

				int rest = size - copy;
				if (rest > 0) {
					leftoverLength = Math.min(rest, leftover.length);

					for (int index = 0; index < leftoverLength; index++) {
						leftover[index] = sink.getFloat(copy + index);
					}
				}

				stalls = 0;
			} else if (more && ++stalls > 8) {
				// The stream claims there is more but produced nothing; stop rather than spin.
				ended = true;
			}

			if (!more) {
				ended = true;
			}
		}

		if (written == 0 && ended) {
			return -1;
		}

		return written;
	}

	@Override
	public void close() {
		try {
			stream.close();
		} catch (IOException ignored) {
			// Nothing useful to do while tearing down.
		}
	}
}
