package com.musicplayer.client.audio;

import java.io.Closeable;

import javax.sound.sampled.AudioFormat;

/**
 * Decodes a song into interleaved float samples (-1..1) at whatever rate and
 * channel count the file uses. The engine converts that to 16 bit PCM.
 */
public interface TrackDecoder extends Closeable {
	AudioFormat format();

	/** Fills {@code out} with interleaved samples, returning how many it wrote, or -1 at the end. */
	int read(float[] out) throws Exception;

	/** Total frames in the song, or -1 when unknown. */
	long totalFrames();

	/** Decodes and throws away frames, for seeking. Returns how many frames were skipped. */
	default long skipFrames(long frames) throws Exception {
		return skipSequential(frames);
	}

	/** Seeks by decoding every frame up to the target. Slower, but never lands mid-frame. */
	default long skipSequential(long frames) throws Exception {
		if (frames <= 0) {
			return 0L;
		}

		int channels = Math.max(1, format().getChannels());
		// Small chunks keep the landing point within a few milliseconds of the target.
		float[] scratch = new float[channels * 512];
		long skipped = 0L;

		while (skipped < frames) {
			int read = read(scratch);

			if (read <= 0) {
				break;
			}

			skipped += read / channels;
		}

		return skipped;
	}

	@Override
	void close();
}
