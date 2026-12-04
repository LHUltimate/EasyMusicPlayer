package com.musicplayer.client.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

import com.musicplayer.model.Track;

/**
 * Streams decoded songs to the sound card on its own thread. It deliberately
 * does not touch the game's sound engine: playback keeps going while the game
 * is paused or a menu is open.
 */
public final class AudioEngine {
	public interface Callback {
		void onFinished();

		void onError(String message);
	}

	public enum State {
		IDLE,
		PLAYING,
		PAUSED
	}

	private static final int CHUNK_FRAMES = 2048;

	private final Object lock = new Object();
	private final Thread thread;

	private Callback callback = new Callback() {
		@Override
		public void onFinished() {
		}

		@Override
		public void onError(String message) {
		}
	};

	private Track pending;
	private volatile long startFrame = -1L;
	private volatile boolean running = true;
	private volatile boolean stopRequest = true;
	private volatile boolean paused;
	private volatile float volume = 0.7F;
	private volatile State state = State.IDLE;
	private volatile long framesPlayed;
	private volatile int frameRate = 44100;
	private volatile long totalFrames = -1L;
	private volatile long seekTarget = -1L;
	private volatile Track current;

	public AudioEngine() {
		this.thread = new Thread(this::workerLoop, "MusicPlayer-Audio");
		this.thread.setDaemon(true);
		this.thread.start();
	}

	public void setCallback(Callback callback) {
		this.callback = callback;
	}

	public void play(Track track) {
		seekTarget = -1L;
		synchronized (lock) {
			pending = track;
			startFrame = -1L;
			stopRequest = true;
			paused = false;
			lock.notifyAll();
		}
	}

	/** Restarts the current song from the given position. */
	public void seekToMillis(long millis) {
		Track track = current;

		if (track == null) {
			return;
		}

		long frames = Math.max(0L, millis) * Math.max(1, frameRate) / 1000L;
		long total = totalFrames;

		if (total > 0L) {
			// Stop half a second short of the end: landing on the very last sample looked
			// exactly like the song finishing, so the player jumped to the next one.
			frames = Math.min(frames, Math.max(0L, total - Math.max(1, frameRate / 2)));
		}

		if (state == State.IDLE) {
			synchronized (lock) {
				pending = track;
				startFrame = frames;
				stopRequest = true;
				paused = false;
				lock.notifyAll();
			}

			return;
		}

		// Report the new spot at once and let the running loop jump there without closing
		// the audio line: tearing the line down and reopening it caused the audible pause.
		framesPlayed = frames;
		seekTarget = frames;
		paused = false;

		synchronized (lock) {
			lock.notifyAll();
		}
	}

	public void stop() {
		seekTarget = -1L;
		synchronized (lock) {
			pending = null;
			startFrame = -1L;
			stopRequest = true;
			paused = false;
			lock.notifyAll();
		}
	}

	public void setPaused(boolean value) {
		paused = value;
		synchronized (lock) {
			lock.notifyAll();
		}
	}

	public void setVolume(float value) {
		this.volume = Math.max(0.0F, Math.min(1.0F, value));
	}

	public State state() {
		return state;
	}

	public Track current() {
		return current;
	}

	public long positionMillis() {
		int rate = frameRate;
		return rate > 0 ? framesPlayed * 1000L / rate : 0L;
	}

	public long durationMillis() {
		int rate = frameRate;
		long total = totalFrames;
		return rate > 0 && total > 0 ? total * 1000L / rate : -1L;
	}

	private void workerLoop() {
		while (running) {
			Track track;
			long offset;

			synchronized (lock) {
				while (running && pending == null) {
					try {
						lock.wait();
					} catch (InterruptedException exception) {
						return;
					}
				}

				if (!running) {
					return;
				}

				track = pending;
				offset = startFrame;
				pending = null;
				startFrame = -1L;
				stopRequest = false;
			}

			playOnce(track, offset);
		}
	}

	private void playOnce(Track track, long startAtFrame) {
		current = track;
		// Report the seek target straight away, so the bar never flashes back to 0:00.
		framesPlayed = Math.max(0L, startAtFrame);
		totalFrames = -1L;

		TrackDecoder decoder = null;
		SourceDataLine line = null;
		boolean finished = false;

		try {
			decoder = TrackDecoders.open(track);
			AudioFormat format = decoder.format();
			int channels = Math.max(1, format.getChannels());
			frameRate = Math.max(4000, Math.round(format.getSampleRate()));
			totalFrames = decoder.totalFrames();

			if (startAtFrame > 0L) {
				framesPlayed = decoder.skipFrames(startAtFrame);
			}

			line = openLine(format);
			float[] samples = new float[channels * CHUNK_FRAMES];
			byte[] bytes = new byte[samples.length * 2];

			if (paused) {
				state = State.PAUSED;
			} else {
				state = State.PLAYING;
				line.start();
			}

			long seeked = -1L;

			while (running && !stopRequest && pending == null) {
				long jump = seekTarget;

				if (jump >= 0L) {
					seekTarget = -1L;
					line.stop();
					line.flush();
					line.start();
					decoder.close();
					decoder = TrackDecoders.open(track);
					framesPlayed = decoder.skipFrames(jump);
					seeked = jump;
					state = State.PLAYING;
					continue;
				}

				if (paused) {
					line.stop();
					line.flush();
					state = State.PAUSED;

					synchronized (lock) {
						while (paused && running && !stopRequest && pending == null) {
							try {
								lock.wait(100L);
							} catch (InterruptedException exception) {
								return;
							}
						}
					}

					if (stopRequest || pending != null || !running) {
						break;
					}

					state = State.PLAYING;
					line.start();
					continue;
				}

				int count = decoder.read(samples);

				if (count <= 0) {
					// A seek can land on a frame the decoder chokes on and report the end of
					// the song. Decode straight through to the same spot once before moving on.
					if (seeked >= 0L && totalFrames > 0L && framesPlayed + frameRate < totalFrames) {
						long target = seeked;
						seeked = -1L;
						decoder.close();
						decoder = TrackDecoders.open(track);
						framesPlayed = decoder.skipSequential(target);
						continue;
					}

					finished = true;
					break;
				}

				seeked = -1L;
				line.write(bytes, 0, encode(samples, count, bytes, volume));
				framesPlayed += count / channels;
			}

			if (finished) {
				line.drain();

				// If the reported length overshot the real audio, trust what was decoded so
				// the seek bar ends up full instead of stalling short of the end.
				if (framesPlayed > 0L) {
					totalFrames = framesPlayed;
				}
			}
		} catch (Throwable throwable) {
			String message = throwable.getMessage() == null ? throwable.toString() : throwable.getMessage();
			callback.onError(message);
		} finally {
			if (line != null) {
				try {
					line.stop();
					line.flush();
					line.close();
				} catch (Exception ignored) {
					// Closing a dead line is best effort.
				}
			}

			if (decoder != null) {
				decoder.close();
			}

			state = State.IDLE;
		}

		if (finished && pending == null && !stopRequest) {
			callback.onFinished();
		}
	}

	private static SourceDataLine openLine(AudioFormat format) throws LineUnavailableException {
		int channels = Math.max(1, format.getChannels());
		float rate = format.getSampleRate() > 0 ? format.getSampleRate() : 44100.0F;
		AudioFormat target = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, rate, 16, channels, channels * 2, rate, false);
		SourceDataLine line = AudioSystem.getSourceDataLine(target);
		line.open(target, CHUNK_FRAMES * target.getFrameSize() * 3);
		return line;
	}

	private static int encode(float[] source, int count, byte[] target, float volume) {
		for (int index = 0; index < count; index++) {
			float value = source[index] * volume;

			if (value > 1.0F) {
				value = 1.0F;
			} else if (value < -1.0F) {
				value = -1.0F;
			}

			int sample = (int) (value * 32767.0F);
			target[index * 2] = (byte) (sample & 0xFF);
			target[index * 2 + 1] = (byte) ((sample >> 8) & 0xFF);
		}

		return count * 2;
	}
}
