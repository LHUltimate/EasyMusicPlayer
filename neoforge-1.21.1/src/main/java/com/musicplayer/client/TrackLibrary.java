package com.musicplayer.client;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.musicplayer.client.art.AlbumNames;
import com.musicplayer.config.MusicConfig;
import com.musicplayer.model.Track;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/** Every song the player can choose from: the game's own music plus imported files. */
public final class TrackLibrary {
	public static final TrackLibrary INSTANCE = new TrackLibrary();

	public record ImportResult(int imported, List<String> skipped) {
		public String message() {
			if (imported == 0 && skipped.isEmpty()) {
				return "Nothing to import.";
			}

			StringBuilder builder = new StringBuilder();

			if (imported > 0) {
				builder.append("Imported ").append(imported).append(imported == 1 ? " song" : " songs");
			}

			if (!skipped.isEmpty()) {
				if (builder.length() > 0) {
					builder.append("; ");
				}
				builder.append("skipped ").append(String.join(", ", skipped));
			}

			return builder + ".";
		}
	}

	private static final Logger LOGGER = LoggerFactory.getLogger("musicplayer");
	private static final Set<String> SUPPORTED = Set.of("ogg", "wav", "mp3");

	private final List<Track> gameTracks = new ArrayList<>();
	private final List<Track> customTracks = new ArrayList<>();
	private boolean loaded;

	private TrackLibrary() {
	}

	public static Path musicDir() {
		return MusicConfig.configDir().resolve("music");
	}

	public synchronized void ensureLoaded() {
		if (!loaded) {
			refresh();
		}
	}

	public synchronized List<Track> gameTracks() {
		ensureLoaded();
		return List.copyOf(gameTracks);
	}

	public synchronized List<Track> customTracks() {
		ensureLoaded();
		return List.copyOf(customTracks);
	}

	/** Imported songs first, then the game's soundtrack. */
	public synchronized List<Track> all() {
		ensureLoaded();
		List<Track> all = new ArrayList<>(customTracks.size() + gameTracks.size());
		all.addAll(customTracks);
		all.addAll(gameTracks);
		return all;
	}

	public synchronized Optional<Track> find(String trackId) {
		for (Track track : all()) {
			if (track.id().equals(trackId)) {
				return Optional.of(track);
			}
		}
		return Optional.empty();
	}

	public synchronized void refresh() {
		gameTracks.clear();
		customTracks.clear();

		try {
			Files.createDirectories(musicDir());
		} catch (IOException exception) {
			LOGGER.warn("Could not create the music folder", exception);
		}

		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft != null) {
			ResourceManager resources = minecraft.getResourceManager();

			if (resources != null) {
				Map<ResourceLocation, Resource> sounds = resources.listResources("sounds", id -> id.getPath().endsWith(".ogg"));
				List<Track> songs = new ArrayList<>();

				for (ResourceLocation id : sounds.keySet()) {
					String path = id.getPath();

					if (path.contains("music") || path.contains("records") || path.contains("jukebox")) {
						songs.add(Track.game(id));
					}
				}

				if (songs.isEmpty()) {
					for (ResourceLocation id : sounds.keySet()) {
						songs.add(Track.game(id));
					}
				}

				songs.sort(Comparator.comparing(Track::name, String.CASE_INSENSITIVE_ORDER));
				gameTracks.addAll(songs);
				loaded = !sounds.isEmpty();
			}
		}

		try (DirectoryStream<Path> stream = Files.newDirectoryStream(musicDir())) {
			for (Path file : stream) {
				if (Files.isRegularFile(file) && isSupported(file)) {
					customTracks.add(Track.custom(file));
				}
			}
		} catch (IOException exception) {
			LOGGER.warn("Could not read the music folder", exception);
		}

		customTracks.sort(Comparator.comparing(Track::name, String.CASE_INSENSITIVE_ORDER));
		createDefaultPlaylists();
	}

	/** Starter playlists, built once from the game's own soundtrack. */
	private void createDefaultPlaylists() {
		List<Track> alphaTracks = new ArrayList<>();
		List<Track> betaTracks = new ArrayList<>();
		List<String> survival = new ArrayList<>();
		List<String> creative = new ArrayList<>();

		for (Track track : gameTracks) {
			switch (AlbumNames.albumFor(track.name())) {
				case 1 -> alphaTracks.add(track);
				case 2 -> betaTracks.add(track);
				default -> {
					// Songs that are on neither album still belong to a mode.
				}
			}

			String path = track.resource() == null ? "" : track.resource().getPath();

			if (path.contains("/music/game/")) {
				if (path.contains("/creative/")) {
					creative.add(track.id());
				} else {
					survival.add(track.id());
				}
			}
		}

		// The album lists follow the records themselves, not the alphabet.
		Comparator<Track> albumOrder = Comparator.comparingInt(track -> AlbumNames.albumOrder(track.name()));
		alphaTracks.sort(albumOrder);
		betaTracks.sort(albumOrder);

		MusicConfig.get().createDefaultPlaylists(idsOf(alphaTracks), idsOf(betaTracks), survival, creative);
	}

	private static List<String> idsOf(List<Track> tracks) {
		List<String> ids = new ArrayList<>(tracks.size());

		for (Track track : tracks) {
			ids.add(track.id());
		}

		return ids;
	}

	/** Deletes one imported file, and any picture next to it, from the music folder. */
	public synchronized boolean deleteTrack(Track track) {
		if (track == null || track.kind() != Track.Kind.CUSTOM || track.file() == null) {
			return false;
		}

		boolean deleted;

		try {
			deleted = Files.deleteIfExists(track.file());
		} catch (IOException exception) {
			LOGGER.warn("Could not delete {}", track.file().getFileName(), exception);
			deleted = false;
		}

		if (deleted) {
			deleteSidecars(track.file());
		}

		refresh();
		return deleted;
	}

	/** Deletes every imported song, returning how many files went. */
	public synchronized int clearCustom() {
		int removed = 0;

		for (Track track : List.copyOf(customTracks)) {
			if (track.file() == null) {
				continue;
			}

			try {
				if (Files.deleteIfExists(track.file())) {
					removed++;
				}

				deleteSidecars(track.file());
			} catch (IOException exception) {
				LOGGER.warn("Could not delete {}", track.file().getFileName(), exception);
			}
		}

		refresh();
		return removed;
	}

	private static void deleteSidecars(Path file) {
		String fileName = file.getFileName().toString();
		int dot = fileName.lastIndexOf('.');
		String base = dot > 0 ? fileName.substring(0, dot) : fileName;

		for (String suffix : IMAGE_SUFFIXES) {
			try {
				Files.deleteIfExists(file.resolveSibling(base + suffix));
			} catch (IOException ignored) {
				// A picture that will not go is not worth failing the delete over.
			}
		}
	}

	private static final String[] IMAGE_SUFFIXES = {".png", ".jpg", ".jpeg"};

	public synchronized ImportResult importFiles(List<Path> sources) {
		int imported = 0;
		List<String> skipped = new ArrayList<>();

		for (Path source : sources) {
			if (source == null) {
				continue;
			}

			String fileName = source.getFileName() == null ? source.toString() : source.getFileName().toString();

			if (!Files.isRegularFile(source)) {
				skipped.add(fileName + " (not a file)");
				continue;
			}

			if (!isSupported(source)) {
				skipped.add(fileName + " (use .ogg, .wav or .mp3)");
				continue;
			}

			try {
				Files.createDirectories(musicDir());
				Files.copy(source, uniqueTarget(fileName), StandardCopyOption.REPLACE_EXISTING);
				imported++;
			} catch (IOException exception) {
				skipped.add(fileName + " (" + exception.getMessage() + ")");
			}
		}

		refresh();
		return new ImportResult(imported, skipped);
	}

	private static Path uniqueTarget(String fileName) {
		Path target = musicDir().resolve(fileName);

		if (!Files.exists(target)) {
			return target;
		}

		int dot = fileName.lastIndexOf('.');
		String base = dot > 0 ? fileName.substring(0, dot) : fileName;
		String extension = dot > 0 ? fileName.substring(dot) : "";

		for (int index = 2; index < 1000; index++) {
			Path candidate = musicDir().resolve(base + " (" + index + ")" + extension);

			if (!Files.exists(candidate)) {
				return candidate;
			}
		}

		return target;
	}

	private static boolean isSupported(Path file) {
		String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
		int dot = name.lastIndexOf('.');
		return dot > 0 && SUPPORTED.contains(name.substring(dot + 1));
	}
}
