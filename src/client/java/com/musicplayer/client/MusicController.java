package com.musicplayer.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.musicplayer.client.art.CoverArtCache;
import com.musicplayer.client.audio.AudioEngine;
import com.musicplayer.config.MusicConfig;
import com.musicplayer.model.Playlist;
import com.musicplayer.model.Track;

import net.minecraft.client.Minecraft;

/** Owns playback state and decides what plays next. */
public final class MusicController {
	private static final MusicController INSTANCE = new MusicController();

	public static MusicController get() {
		return INSTANCE;
	}

	private final AudioEngine engine = new AudioEngine();
	private final List<Track> queue = new ArrayList<>();
	private int queueIndex = -1;
	private Track current;
	private volatile String lastError;

	private MusicController() {
		engine.setVolume(MusicConfig.get().volume());
		engine.setCallback(new AudioEngine.Callback() {
			@Override
			public void onFinished() {
				Minecraft minecraft = Minecraft.getInstance();

				if (minecraft != null) {
					minecraft.execute(MusicController.this::handleTrackFinished);
				}
			}

			@Override
			public void onError(String message) {
				lastError = message;
			}
		});
	}

	private void handleTrackFinished() {
		MusicConfig config = MusicConfig.get();

		if (!config.isAutoAdvance()) {
			stop();
			return;
		}

		// Looping wraps around the list; with it off the player stops after the last song.
		if (!config.isLoop() && !config.isShuffle() && queueIndex >= 0 && queueIndex + 1 >= pool().size()) {
			stop();
			return;
		}

		next();
	}

	/**
	 * Switches the whole mod on or off. Off hands the music back to the game: nothing
	 * of ours plays and vanilla music is not silenced.
	 */
	public void setPlayerEnabled(boolean enabled) {
		MusicConfig config = MusicConfig.get();
		config.setPlayerEnabled(enabled);
		config.save();

		if (!enabled) {
			stop();
			lastError = null;
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft != null) {
			minecraft.getMusicManager().stopPlaying();
		}
	}

	public boolean isActive() {
		return current != null;
	}

	public Track current() {
		return current;
	}

	public AudioEngine.State state() {
		return engine.state();
	}

	public long positionMillis() {
		return engine.positionMillis();
	}

	public long durationMillis() {
		return engine.durationMillis();
	}

	/** Jumps to a position given as 0..1 of the song. */
	public void seekToFraction(double fraction) {
		long duration = engine.durationMillis();

		if (duration > 0L) {
			engine.seekToMillis((long) (Math.max(0.0D, Math.min(1.0D, fraction)) * duration));
		}
	}

	public double progressFraction() {
		long duration = engine.durationMillis();

		if (duration <= 0L) {
			return 0.0D;
		}

		return Math.max(0.0D, Math.min(1.0D, (double) engine.positionMillis() / (double) duration));
	}

	public String lastError() {
		return lastError;
	}

	public void clearError() {
		lastError = null;
	}

	public float volume() {
		return MusicConfig.get().volume();
	}

	public void setVolume(float volume) {
		MusicConfig.get().setVolume(volume);
		engine.setVolume(MusicConfig.get().volume());
	}

	/** Plays a song now, using the whole library as the queue. */
	public void playNow(Track track) {
		if (indexOf(track) < 0) {
			queue.clear();
			queue.addAll(TrackLibrary.INSTANCE.all());
		}

		queueIndex = indexOf(track);
		start(track);
	}

	public void playPlaylist(Playlist playlist) {
		queue.clear();

		for (String id : playlist.tracks()) {
			TrackLibrary.INSTANCE.find(id).ifPresent(queue::add);
		}

		if (queue.isEmpty()) {
			lastError = "That playlist has no songs left";
			return;
		}

		queueIndex = 0;
		start(queue.get(0));
	}

	/** Plays a playlist starting from one of its songs. */
	public void playPlaylistFrom(Playlist playlist, Track track) {
		queue.clear();

		for (String id : playlist.tracks()) {
			TrackLibrary.INSTANCE.find(id).ifPresent(queue::add);
		}

		int index = indexOf(track);

		if (index < 0) {
			playPlaylist(playlist);
			return;
		}

		queueIndex = index;
		start(queue.get(index));
	}

	public void togglePause() {
		if (current == null) {
			String last = MusicConfig.get().lastTrack();
			Track track = last == null ? null : TrackLibrary.INSTANCE.find(last).orElse(null);

			if (track == null) {
				next();
			} else {
				playNow(track);
			}

			return;
		}

		switch (engine.state()) {
			case PLAYING -> engine.setPaused(true);
			case PAUSED -> engine.setPaused(false);
			default -> engine.play(current);
		}
	}

	public void next() {
		List<Track> pool = pool();

		if (pool.isEmpty()) {
			stop();
			return;
		}

		MusicConfig config = MusicConfig.get();

		if (config.isShuffle()) {
			start(shufflePick(pool));
			return;
		}

		int start = queueIndex < 0 ? 0 : queueIndex + 1;

		for (int offset = 0; offset < pool.size(); offset++) {
			int index = Math.floorMod(start + offset, pool.size());
			Track track = pool.get(index);

			if (config.isDisabled(track.id()) && pool.size() > 1) {
				continue;
			}

			queueIndex = index;
			start(track);
			return;
		}

		queueIndex = Math.floorMod(start, pool.size());
		start(pool.get(queueIndex));
	}

	public void previous() {
		List<Track> pool = pool();

		if (pool.isEmpty()) {
			stop();
			return;
		}

		int start = queueIndex <= 0 ? pool.size() - 1 : queueIndex - 1;

		for (int offset = 0; offset < pool.size(); offset++) {
			int index = Math.floorMod(start - offset, pool.size());
			Track track = pool.get(index);

			if (MusicConfig.get().isDisabled(track.id()) && pool.size() > 1) {
				continue;
			}

			queueIndex = index;
			start(track);
			return;
		}

		queueIndex = Math.floorMod(start, pool.size());
		start(pool.get(queueIndex));
	}

	public void stop() {
		engine.stop();
		current = null;
	}

	private Track shufflePick(List<Track> pool) {
		List<Track> candidates = new ArrayList<>();

		for (Track track : pool) {
			if (current != null && track.id().equals(current.id())) {
				continue;
			}

			if (MusicConfig.get().isDisabled(track.id())) {
				continue;
			}

			candidates.add(track);
		}

		if (candidates.isEmpty()) {
			for (Track track : pool) {
				if (current == null || !track.id().equals(current.id())) {
					candidates.add(track);
				}
			}
		}

		if (candidates.isEmpty()) {
			candidates.addAll(pool);
		}

		Track pick = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
		queueIndex = indexOf(pick);
		return pick;
	}

	private List<Track> pool() {
		if (!queue.isEmpty()) {
			return new ArrayList<>(queue);
		}
		return TrackLibrary.INSTANCE.all();
	}

	private int indexOf(Track track) {
		for (int index = 0; index < queue.size(); index++) {
			if (queue.get(index).id().equals(track.id())) {
				return index;
			}
		}
		return -1;
	}

	private void start(Track track) {
		if (!MusicConfig.get().isPlayerEnabled()) {
			return;
		}

		current = track;
		CoverArtCache.preload(track);
		MusicConfig.get().setLastTrack(track.id());
		engine.setVolume(MusicConfig.get().volume());
		engine.play(track);
	}
}
