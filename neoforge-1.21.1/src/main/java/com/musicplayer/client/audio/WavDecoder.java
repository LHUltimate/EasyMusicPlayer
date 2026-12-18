package com.musicplayer.client.audio;

import java.io.IOException;
import java.nio.file.Path;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

/** Plays .wav (and anything else the JDK's sound system can read) using javax.sound. */
public final class WavDecoder implements TrackDecoder {
	private final Path file;
	private final AudioFormat format;
	private final byte[] raw = new byte[32768];
	private final long totalFrames;
	private AudioInputStream stream;
	private int rawPosition;
	private int rawLength;

	public WavDecoder(Path file) throws Exception {
		this.file = file;
		this.stream = open(file);
		this.format = stream.getFormat();
		long frames = stream.getFrameLength();
		this.totalFrames = frames == AudioSystem.NOT_SPECIFIED ? -1L : frames;
	}

	private static AudioInputStream open(Path file) throws Exception {
		AudioInputStream base = AudioSystem.getAudioInputStream(file.toFile());
		AudioFormat source = base.getFormat();
		float rate = source.getSampleRate() > 0 ? source.getSampleRate() : 44100.0F;
		int channels = Math.max(1, source.getChannels());
		AudioFormat target = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, rate, 16, channels, channels * 2, rate, false);

		try {
			return AudioSystem.getAudioInputStream(target, base);
		} catch (IllegalArgumentException exception) {
			if (source.matches(target)) {
				return base;
			}

			base.close();
			throw exception;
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

	/** WAV is uncompressed, so a seek is just reopening the file and skipping bytes. */
	@Override
	public long skipFrames(long frames) throws Exception {
		if (frames <= 0L) {
			return 0L;
		}

		AudioInputStream fresh;

		try {
			fresh = open(file);
		} catch (Exception exception) {
			return TrackDecoder.super.skipFrames(frames);
		}

		stream.close();
		stream = fresh;
		rawPosition = 0;
		rawLength = 0;

		long bytes = frames * Math.max(1, format.getFrameSize());
		long skipped = 0L;

		try {
			while (skipped < bytes) {
				long step = fresh.skip(bytes - skipped);

				if (step <= 0L) {
					break;
				}

				skipped += step;
			}
		} catch (IOException exception) {
			skipped = 0L;
		}

		return skipped / Math.max(1, format.getFrameSize());
	}

	@Override
	public int read(float[] out) {
		int written = 0;

		while (written < out.length) {
			if (rawLength - rawPosition >= 2) {
				int samples = Math.min(out.length - written, (rawLength - rawPosition) / 2);

				for (int i = 0; i < samples; i++) {
					int low = raw[rawPosition++] & 0xFF;
					int high = raw[rawPosition++] & 0xFF;
					short value = (short) (low | (high << 8));
					out[written++] = value / 32768.0F;
				}

				continue;
			}

			int stray = rawLength - rawPosition;
			if (stray == 1) {
				raw[0] = raw[rawPosition];
			}
			rawPosition = 0;
			rawLength = stray;

			int read;
			try {
				read = stream.read(raw, rawLength, raw.length - rawLength);
			} catch (IOException exception) {
				read = -1;
			}

			if (read <= 0) {
				break;
			}

			rawLength += read;
		}

		return written == 0 ? -1 : written;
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
