package com.musicplayer.config;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.musicplayer.model.Playlist;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Everything the mod remembers between sessions: volume, shuffle, the songs you
 * never want to hear and your playlists. Stored in {@code config/musicplayer/config.json}.
 */
public final class MusicConfig {
	private static final Logger LOGGER = LoggerFactory.getLogger("musicplayer");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final int DEFAULT_VERSION = 2;

	private static MusicConfig instance;

	private float volume = 0.7F;
	private boolean shuffle = false;
	private boolean autoAdvance = true;
	/** When on, the mod plays music; when off the game's own music behaves normally. */
	private boolean playerEnabled = true;
	/** When on, the song list wraps around instead of stopping at the end. */
	private boolean loop = true;
	/** Set once the starter playlists exist, so deleting them stays deleted. */
	private boolean defaultsCreated;
	/** Bumped when the starter lists change, so an old profile gets them once more. */
	private int defaultsVersion;
	/** 0 A-Z, 1 Z-A, 2 newest first, 3 oldest first. */
	private int sortMode;
	private boolean hudEnabled = true;
	private int hudCorner = 0;
	private boolean sfxEnabled = true;
	private List<String> disabledTracks = new ArrayList<>();
	private List<Playlist> playlists = new ArrayList<>();
	private String lastTrack;

	/** Not persisted: which playlist the library tab adds songs to. */
	private transient String selectedPlaylist;
	private transient Path file;

	private MusicConfig() {
	}

	public static synchronized MusicConfig get() {
		if (instance == null) {
			instance = load();
		}
		return instance;
	}

	public static Path configDir() {
		return FabricLoader.getInstance().getConfigDir().resolve("musicplayer");
	}

	private static MusicConfig load() {
		Path path = configDir().resolve("config.json");
		MusicConfig config = new MusicConfig();
		config.file = path;

		if (Files.exists(path)) {
			try (BufferedReader reader = Files.newBufferedReader(path)) {
				MusicConfig loaded = GSON.fromJson(reader, MusicConfig.class);
				if (loaded != null) {
					config = loaded;
					config.file = path;
				}
			} catch (Exception exception) {
				LOGGER.warn("Could not read music player config, starting fresh", exception);
			}
		}

		if (config.disabledTracks == null) {
			config.disabledTracks = new ArrayList<>();
		}
		if (config.playlists == null) {
			config.playlists = new ArrayList<>();
		}
		if (config.volume < 0.0F || config.volume > 1.0F) {
			config.volume = 0.7F;
		}

		return config;
	}

	public synchronized void save() {
		if (file == null) {
			file = configDir().resolve("config.json");
		}

		try {
			Files.createDirectories(file.getParent());
			try (BufferedWriter writer = Files.newBufferedWriter(file)) {
				GSON.toJson(this, writer);
			}
		} catch (IOException exception) {
			LOGGER.warn("Could not save music player config", exception);
		}
	}

	public float volume() {
		return volume;
	}

	public void setVolume(float volume) {
		this.volume = Math.max(0.0F, Math.min(1.0F, volume));
	}

	public boolean isShuffle() {
		return shuffle;
	}

	public void setShuffle(boolean shuffle) {
		this.shuffle = shuffle;
	}

	public boolean isHudEnabled() {
		return hudEnabled;
	}

	public void setHudEnabled(boolean hudEnabled) {
		this.hudEnabled = hudEnabled;
	}

	/** 0 = top left, 1 = top right, 2 = bottom left, 3 = bottom right. */
	public int hudCorner() {
		return hudCorner < 0 || hudCorner > 3 ? 0 : hudCorner;
	}

	public void setHudCorner(int hudCorner) {
		this.hudCorner = Math.floorMod(hudCorner, 4);
	}

	/** Whether the player's own buttons make a click sound. */
	public boolean isSfxEnabled() {
		return sfxEnabled;
	}

	public void setSfxEnabled(boolean sfxEnabled) {
		this.sfxEnabled = sfxEnabled;
	}

	public boolean isAutoAdvance() {
		return autoAdvance;
	}

	public void setAutoAdvance(boolean autoAdvance) {
		this.autoAdvance = autoAdvance;
	}

	/** Off means the mod steps aside and the game's own music plays as usual. */
	public boolean isPlayerEnabled() {
		return playerEnabled;
	}

	public void setPlayerEnabled(boolean playerEnabled) {
		this.playerEnabled = playerEnabled;
	}

	/** When on, the song list wraps around at the end instead of stopping. */
	public boolean isLoop() {
		return loop;
	}

	public void setLoop(boolean loop) {
		this.loop = loop;
	}

	/** 0 A-Z, 1 Z-A, 2 newest first, 3 oldest first. */
	public int sortMode() {
		return Math.floorMod(sortMode, 4);
	}

	public void setSortMode(int sortMode) {
		this.sortMode = Math.floorMod(sortMode, 4);
		save();
	}

	public String lastTrack() {
		return lastTrack;
	}

	public void setLastTrack(String lastTrack) {
		this.lastTrack = lastTrack;
	}

	public boolean isDisabled(String trackId) {
		return disabledTracks.contains(trackId);
	}

	/** Marks a song as one that should never be picked automatically. */
	public void setDisabled(String trackId, boolean disabled) {
		if (disabled) {
			if (!disabledTracks.contains(trackId)) {
				disabledTracks.add(trackId);
			}
		} else {
			disabledTracks.remove(trackId);
		}
		save();
	}

	public List<Playlist> playlists() {
		if (playlists == null) {
			playlists = new ArrayList<>();
		}
		return playlists;
	}

	public Playlist playlist(String name) {
		for (Playlist playlist : playlists()) {
			if (playlist.name().equalsIgnoreCase(name)) {
				return playlist;
			}
		}
		return null;
	}

	/**
	 * Creates the starter playlists the first time the library has songs: the two mode
	 * lists and one list per soundtrack album, in library order.
	 */
	public synchronized void createDefaultPlaylists(List<String> alpha, List<String> beta, List<String> survival,
			List<String> creative) {
		if (defaultsCreated && defaultsVersion >= DEFAULT_VERSION) {
			return;
		}

		if (alpha.isEmpty() && beta.isEmpty() && survival.isEmpty() && creative.isEmpty()) {
			return;
		}

		// Adding only what is missing means a list that was deleted on purpose earlier
		// stays gone, while one deleted by accident comes back with this version bump.
		addDefault("Survival", survival);
		addDefault("Creative", creative);
		addDefault("Volume Alpha", alpha);
		addDefault("Volume Beta", beta);
		defaultsCreated = true;
		defaultsVersion = DEFAULT_VERSION;
		save();
	}

	private void addDefault(String name, List<String> trackIds) {
		if (trackIds.isEmpty() || playlist(name) != null) {
			return;
		}

		Playlist playlist = new Playlist(name);

		for (String id : trackIds) {
			playlist.add(id);
		}

		playlists().add(playlist);
	}

	public Playlist addPlaylist(String name) {
		String trimmed = name == null ? "" : name.trim();
		if (trimmed.isEmpty() || playlist(trimmed) != null) {
			return null;
		}

		Playlist playlist = new Playlist(trimmed);
		playlists().add(playlist);
		save();
		return playlist;
	}

	public void removePlaylist(Playlist playlist) {
		playlists().remove(playlist);
		if (playlist.name().equalsIgnoreCase(selectedPlaylist)) {
			selectedPlaylist = null;
		}
		save();
	}

	public String selectedPlaylist() {
		Playlist playlist = selectedPlaylist == null ? null : playlist(selectedPlaylist);
		return playlist == null ? null : playlist.name();
	}

	public void setSelectedPlaylist(String name) {
		this.selectedPlaylist = name;
	}

	/** The playlist the library tab adds songs to, or {@code null} if none exists yet. */
	public Playlist targetPlaylist() {
		String selected = selectedPlaylist();
		if (selected != null) {
			return playlist(selected);
		}
		return playlists().isEmpty() ? null : playlists().get(0);
	}
}
