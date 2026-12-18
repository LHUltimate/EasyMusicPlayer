package com.musicplayer.client.gui;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.musicplayer.client.MusicController;
import com.musicplayer.client.MusicUiState;

import com.musicplayer.client.TrackLibrary;
import com.musicplayer.client.art.CoverArtCache;
import com.musicplayer.client.audio.AudioEngine;
import com.musicplayer.config.MusicConfig;
import com.musicplayer.model.Playlist;
import com.musicplayer.model.Track;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The player screen. The left column is the song that is playing, the right
 * column is the song list, so the list has most of the window.
 */
public class MusicScreen extends Screen {
	private enum Tab {
		LIBRARY,
		PLAYLISTS,
		IMPORT
	}

	private static final int ROW_HEIGHT = 18;

	private final Screen parent;
	private final List<TrackRow> trackRows = new ArrayList<>();
	private final List<PlaylistRow> playlistRows = new ArrayList<>();

	private Tab tab = Tab.LIBRARY;
	private Playlist viewing;
	private List<Track> tracks = List.of();
	private int scroll;

	private EditBox searchBox;
	private EditBox nameBox;
	private EditBox pathBox;
	private Button playButton;
	private Button shuffleButton;

	private String search = "";
	private String status;
	private long statusUntil;
	/** Which tab a playlist was opened from, so Back returns there. */
	private Tab returnTab = Tab.LIBRARY;
	/** What was selected before the click that selected a playlist, and when. */
	private String selectionBefore;
	private long selectionAt;


	public MusicScreen(Screen parent) {
		super(Component.literal("Music Player"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		TrackLibrary.INSTANCE.ensureLoaded();
		CoverArtCache.preload(MusicController.get().current());
		trackRows.clear();
		playlistRows.clear();

		int left = panelLeft();
		int top = panelTop();
		int width = panelWidth();
		int cardX = cardX();
		int cardWidth = cardWidth();
		int columnX = columnX();
		int columnWidth = columnWidth();

		addRenderableWidget(MusicButton.of("Settings", button -> openSettings(), left + width - 76, top + 4, 70, 16));

		// Left column: the song that is playing. Everything is positioned from the card
		// bottom upwards so nothing can fall off a short window.
		addRenderableWidget(new SeekBar(cardX + 8, seekBarY(), cardWidth - 16, 10));

		int small = 40;
		int wide = cardWidth - 16 - small * 2 - 8;

		addRenderableWidget(MusicButton.of("<<", button -> MusicController.get().previous(),
				cardX + 8, transportY(), small, 18));
		playButton = addRenderableWidget(MusicButton.of("Play", button -> MusicController.get().togglePause(),
				cardX + 12 + small, transportY(), wide, 18));
		addRenderableWidget(MusicButton.of(">>", button -> MusicController.get().next(),
				cardX + 16 + small + wide, transportY(), small, 18));

		addRenderableWidget(new VolumeSlider(cardX + 8, volumeY(), cardWidth - 16, 18, MusicConfig.get().volume()));
		shuffleButton = addRenderableWidget(MusicButton.of("Shuffle", button -> {
			MusicConfig.get().setShuffle(!MusicConfig.get().isShuffle());
			MusicConfig.get().save();
		}, cardX + 8, shuffleY(), cardWidth - 16, 18));

		// Right column: what is in the library.
		if (viewing == null) {
			int tabWidth = 74;
			addRenderableWidget(MusicButton.of("Library", button -> switchTab(Tab.LIBRARY),
					columnX + 4, top + 30, tabWidth, 18));
			addRenderableWidget(MusicButton.of("Playlists", button -> switchTab(Tab.PLAYLISTS),
					columnX + 8 + tabWidth, top + 30, tabWidth, 18));
			addRenderableWidget(MusicButton.of("My Music", button -> switchTab(Tab.IMPORT),
					columnX + 12 + tabWidth * 2, top + 30, tabWidth, 18));
		} else {
			addRenderableWidget(MusicButton.of("Back", button -> closePlaylist(), columnX + 4, top + 30, 56, 18));
			addRenderableWidget(MusicButton.of("Play All", button -> playPlaylist(viewing),
					columnX + 64, top + 30, 70, 18));
		}

		if (viewing == null) {
			switch (tab) {
				case LIBRARY -> {
					searchBox = new EditBox(this.font, columnX + 4, top + 52, columnWidth - 30, 18,
							Component.literal("Search"));
					searchBox.setHint(Component.literal("Search Songs"));
					searchBox.setValue(search);
					searchBox.setResponder(value -> {
						search = value;
						scroll = 0;
						refreshEntries();
						updateRows();
					});
					addRenderableWidget(searchBox);
					// A small square button that cycles the order: A-Z, Z-A, newest, oldest.
					addRenderableWidget(new SortButton(columnX + columnWidth - 22, top + 52, 18, () -> {
						MusicConfig.get().setSortMode(MusicConfig.get().sortMode() + 1);
						scroll = 0;
						refreshEntries();
						updateRows();
					}));
				}
				case PLAYLISTS -> {
					nameBox = new EditBox(this.font, columnX + 4, top + 52, columnWidth - 76, 18,
							Component.literal("Playlist name"));
					nameBox.setHint(Component.literal("New Playlist Name"));
					addRenderableWidget(nameBox);
					addRenderableWidget(MusicButton.of("Create", button -> createPlaylist(),
							columnX + columnWidth - 68, top + 52, 64, 18));
				}
				case IMPORT -> {
					pathBox = new EditBox(this.font, columnX + 4, top + 52, columnWidth - 96, 18,
							Component.literal("File path"));
					pathBox.setHint(Component.literal("Paste a Path to a File"));
					addRenderableWidget(pathBox);
					addRenderableWidget(MusicButton.of("Import", button -> importFromBox(),
							columnX + columnWidth - 88, top + 52, 80, 18));
					// Three buttons sharing the column, so none of them can run off the edge.
					int third = Math.max(44, (columnWidth - 12) / 3);
					addRenderableWidget(MusicButton.of("Choose...", button -> chooseFiles(),
							columnX + 4, top + 74, third, 18));
					addRenderableWidget(MusicButton.of("Open Folder", button -> openMusicFolder(),
							columnX + 8 + third, top + 74, third, 18));
					addRenderableWidget(MusicButton.of("Rescan", button -> rescan(),
							columnX + 12 + third * 2, top + 74, third, 18));
				}
			}
		}

		int rows = visibleRows();

		if (viewing != null || tab == Tab.LIBRARY) {
			TrackRow.Action action = viewing == null ? TrackRow.Action.ADD : TrackRow.Action.REMOVE;

			// On the library tab the playlists sit in the same list as the songs, so one
			// scroll moves the whole page; a slot is either a playlist or a song.
			if (viewing == null) {
				for (int index = 0; index < rows; index++) {
					playlistRows.add(addRenderableWidget(new PlaylistRow(columnX + 4,
							listTop() + index * ROW_HEIGHT, columnWidth - 8, ROW_HEIGHT, this::playPlaylist,
							this::openPlaylist, this::selectPlaylist, this::deletePlaylist)));
				}
			}

			for (int index = 0; index < rows; index++) {
				TrackRow row = new TrackRow(columnX + 4, listTop() + index * ROW_HEIGHT, columnWidth - 8, ROW_HEIGHT,
						action, this::playTrack, this::toggleDisabled, this::actionOnTrack,
						viewing == null ? this::deleteTrack : null);
				trackRows.add(addRenderableWidget(row));
			}
		} else if (tab == Tab.PLAYLISTS) {
			for (int index = 0; index < rows; index++) {
				PlaylistRow row = new PlaylistRow(columnX + 4, listTop() + index * ROW_HEIGHT, columnWidth - 8,
						ROW_HEIGHT, this::playPlaylist, this::openPlaylist, this::selectPlaylist,
						this::deletePlaylist);
				playlistRows.add(addRenderableWidget(row));
			}
		}

		addRenderableWidget(MusicButton.of("Done", button -> onClose(),
				left + width - 64, top + panelHeight() - 22, 58, 16));

		refreshEntries();
		updateRows();
	}

	private void switchTab(Tab newTab) {
		this.tab = newTab;
		this.viewing = null;
		this.scroll = 0;
		rebuildWidgets();
	}

	private void openPlaylist(Playlist playlist) {
		// Opening with a second click must not leave the playlist selected: the first
		// click of that pair only selected it, so put the earlier choice back.
		if (System.currentTimeMillis() - selectionAt < 800L && selectionBefore != null
				&& playlist.name().equalsIgnoreCase(MusicConfig.get().selectedPlaylist())) {
			MusicConfig.get().setSelectedPlaylist(selectionBefore);
		}

		selectionBefore = null;
		this.returnTab = this.tab;
		this.viewing = playlist;
		this.scroll = 0;
		rebuildWidgets();
	}

	private void closePlaylist() {
		this.viewing = null;
		this.tab = this.returnTab;
		this.scroll = 0;
		rebuildWidgets();
	}

	private void openSettings() {
		Minecraft minecraft = this.minecraft;

		if (minecraft != null) {
			minecraft.setScreen(new MusicSettingsScreen(this));
		}
	}

	private void refreshEntries() {
		if (viewing != null) {
			List<Track> resolved = new ArrayList<>();

			for (String id : viewing.tracks()) {
				TrackLibrary.INSTANCE.find(id).ifPresent(resolved::add);
			}

			tracks = resolved;
		} else if (tab == Tab.LIBRARY) {
			List<Track> all = TrackLibrary.INSTANCE.all();

			if (search == null || search.isBlank()) {
				tracks = sorted(all);
			} else {
				String needle = search.toLowerCase(Locale.ROOT);
				List<Track> filtered = new ArrayList<>();

				for (Track track : all) {
					if (track.name().toLowerCase(Locale.ROOT).contains(needle)) {
						filtered.add(track);
					}
				}

				tracks = sorted(filtered);
			}
		} else {
			tracks = List.of();
		}

		scroll = Math.max(0, Math.min(scroll, maxScroll()));
	}

	/** The library order chosen with the square sort button. */
	private List<Track> sorted(List<Track> source) {
		List<Track> sorted = new ArrayList<>(source);

		switch (MusicConfig.get().sortMode()) {
			case 1 -> sorted.sort(Comparator.comparing(Track::name, String.CASE_INSENSITIVE_ORDER).reversed());
			case 2 -> sorted.sort(Comparator.comparingLong(this::addedAt).reversed());
			case 3 -> sorted.sort(Comparator.comparingLong(this::addedAt));
			default -> sorted.sort(Comparator.comparing(Track::name, String.CASE_INSENSITIVE_ORDER));
		}

		return sorted;
	}

	/** When a song was added: the file's timestamp, or 0 for the game's own music. */
	private long addedAt(Track track) {
		if (track.kind() != Track.Kind.CUSTOM || track.file() == null) {
			return 0L;
		}

		try {
			return Files.getLastModifiedTime(track.file()).toMillis();
		} catch (IOException exception) {
			return 0L;
		}
	}

	private void updateRows() {
		if (viewing != null) {
			for (int index = 0; index < trackRows.size(); index++) {
				int entry = scroll + index;
				trackRows.get(index).setTrack(entry < tracks.size() ? tracks.get(entry) : null);
			}

			return;
		}

		if (tab == Tab.LIBRARY) {
			List<Playlist> playlists = MusicConfig.get().playlists();
			int playlistCount = playlists.size();

			for (int index = 0; index < trackRows.size(); index++) {
				int entry = scroll + index;

				if (entry < playlistCount) {
					trackRows.get(index).setTrack(null);
				} else {
					int song = entry - playlistCount;
					trackRows.get(index).setTrack(song < tracks.size() ? tracks.get(song) : null);
				}
			}

			for (int index = 0; index < playlistRows.size(); index++) {
				int entry = scroll + index;
				playlistRows.get(index).setPlaylist(entry < playlistCount ? playlists.get(entry) : null);
			}

			return;
		}

		if (tab == Tab.PLAYLISTS) {
			List<Playlist> playlists = MusicConfig.get().playlists();

			for (int index = 0; index < playlistRows.size(); index++) {
				int entry = scroll + index;
				playlistRows.get(index).setPlaylist(entry < playlists.size() ? playlists.get(entry) : null);
			}
		}
	}

	private int maxScroll() {
		int total;

		if (viewing != null) {
			total = tracks.size();
		} else {
			total = switch (tab) {
				case LIBRARY -> MusicConfig.get().playlists().size() + tracks.size();
				case PLAYLISTS -> MusicConfig.get().playlists().size();
				case IMPORT -> 0;
			};
		}

		return Math.max(0, total - visibleRows());
	}

	private void setStatus(String message) {
		this.status = message;
		this.statusUntil = System.currentTimeMillis() + 6000L;
	}

	private void playTrack(Track track) {
		if (viewing != null) {
			MusicController.get().playPlaylistFrom(viewing, track);

			if (MusicController.get().lastError() != null) {
				setStatus(MusicController.get().lastError());
				MusicController.get().clearError();
			}

			return;
		}

		MusicController.get().playNow(track);
		MusicController.get().clearError();
	}

	/** One click on a playlist makes it the target for every + in the library. */
	private void selectPlaylist(Playlist playlist) {
		selectionBefore = MusicConfig.get().selectedPlaylist();
		selectionAt = System.currentTimeMillis();
		MusicConfig.get().setSelectedPlaylist(playlist.name());
		setStatus("+ adds songs to " + playlist.name() + ".");
		updateRows();
	}

	private void playPlaylist(Playlist playlist) {
		MusicConfig.get().setSelectedPlaylist(playlist.name());
		MusicController.get().playPlaylist(playlist);

		if (MusicController.get().lastError() != null) {
			setStatus(MusicController.get().lastError());
			MusicController.get().clearError();
		} else {
			setStatus("Playing " + playlist.name() + ".");
		}

		updateRows();
	}

	private void deletePlaylist(Playlist playlist) {
		if (viewing == playlist) {
			viewing = null;
		}

		MusicConfig.get().removePlaylist(playlist);
		setStatus("Deleted " + playlist.name() + ".");

		if (viewing == null) {
			// The library list shifts up when a playlist goes, so lay it out again.
			rebuildWidgets();
		}

		refreshEntries();
		updateRows();
	}

	private void createPlaylist() {
		String name = nameBox == null ? "" : nameBox.getValue();
		Playlist created = MusicConfig.get().addPlaylist(name);

		if (created == null) {
			setStatus(name == null || name.isBlank() ? "Type a playlist name first."
					: "A playlist called \"" + name.trim() + "\" already exists.");
		} else {
			MusicConfig.get().setSelectedPlaylist(created.name());
			setStatus("Created playlist " + created.name() + ".");
			if (nameBox != null) {
				nameBox.setValue("");
			}
			refreshEntries();
			rebuildWidgets();
			return;
		}

		refreshEntries();
		updateRows();
	}

	private void actionOnTrack(Track track) {
		if (viewing != null) {
			viewing.remove(track.id());
			MusicConfig.get().save();
			setStatus("Removed \"" + track.name() + "\" from " + viewing.name() + ".");
			refreshEntries();
			updateRows();
			return;
		}

		addToPlaylist(track);
	}

	private void addToPlaylist(Track track) {
		Playlist target = MusicConfig.get().targetPlaylist();

		if (target == null) {
			setStatus("Open the Playlists tab and create one first.");
			return;
		}

		if (target.add(track.id())) {
			MusicConfig.get().save();
			setStatus("Added \"" + track.name() + "\" to " + target.name() + ".");
		} else {
			setStatus("\"" + track.name() + "\" is already in " + target.name() + ".");
		}

		updateRows();
	}

	private void toggleDisabled(Track track) {
		MusicConfig config = MusicConfig.get();
		boolean disabled = !config.isDisabled(track.id());
		config.setDisabled(track.id(), disabled);
		setStatus((disabled ? "Won't auto-play: " : "Will auto-play again: ") + track.name() + ".");
		updateRows();
	}

	/** Removes one imported song from the library and from disk. */
	private void deleteTrack(Track track) {
		Track playing = MusicController.get().current();

		if (playing != null && playing.id().equals(track.id())) {
			MusicController.get().stop();
		}

		boolean deleted = TrackLibrary.INSTANCE.deleteTrack(track);
		setStatus((deleted ? "Deleted \"" : "Could not delete \"") + track.name() + "\".");
		refreshEntries();
		updateRows();
	}

	/** Opens the operating system's file picker and imports whatever was chosen. */
	private void chooseFiles() {
		setStatus("Choose your music in the file window.");

		Thread thread = new Thread(() -> {
			List<Path> chosen = MusicFileDialog.choose();

			if (chosen.isEmpty()) {
				return;
			}

			Minecraft minecraft = Minecraft.getInstance();

			if (minecraft != null) {
				minecraft.execute(() -> importPaths(chosen));
			}
		}, "MusicPlayer-FileDialog");
		thread.setDaemon(true);
		thread.start();
	}

	private void importFromBox() {
		String raw = pathBox == null ? "" : pathBox.getValue().trim();

		if (raw.isEmpty()) {
			setStatus("Paste a file path first.");
			return;
		}

		List<Path> paths = new ArrayList<>();

		for (String piece : raw.split("[;\n]")) {
			String candidate = piece.trim();

			if (candidate.startsWith("\"") && candidate.endsWith("\"") && candidate.length() > 1) {
				candidate = candidate.substring(1, candidate.length() - 1);
			}

			if (!candidate.isEmpty()) {
				paths.add(Path.of(candidate));
			}
		}

		importPaths(paths);

		if (pathBox != null) {
			pathBox.setValue("");
		}
	}

	private void importPaths(List<Path> paths) {
		TrackLibrary.ImportResult result = TrackLibrary.INSTANCE.importFiles(paths);
		setStatus(result.message());
		refreshEntries();
		updateRows();
	}

	private void rescan() {
		TrackLibrary.INSTANCE.refresh();
		refreshEntries();
		updateRows();
		setStatus("Library rescanned: " + TrackLibrary.INSTANCE.all().size() + " songs.");
	}

	private void openMusicFolder() {
		try {
			Files.createDirectories(TrackLibrary.musicDir());
			Path folder = TrackLibrary.musicDir().toAbsolutePath();

			if (Desktop.isDesktopSupported()) {
				Desktop.getDesktop().open(folder.toFile());
				setStatus("Opened the music folder.");
			} else {
				Minecraft.getInstance().keyboardHandler.setClipboard(folder.toString());
				setStatus("Folder path copied to the clipboard.");
			}
		} catch (Exception exception) {
			setStatus("Could not open the folder. Use Choose instead.");
		}
	}

	@Override
	public void onFilesDrop(List<Path> paths) {
		if (!paths.isEmpty()) {
			importPaths(paths);
		}
	}

	@Override
	public void added() {
		MusicUiState.opened();
		super.added();
	}

	@Override
	public void removed() {
		MusicUiState.closed();
		super.removed();
	}

	@Override
	public void onClose() {
		MusicConfig.get().save();
		Minecraft minecraft = this.minecraft;

		if (minecraft != null) {
			minecraft.setScreen(this.parent);
		}
	}

	/** The screen draws its own dim backdrop, so vanilla's background is skipped. */
	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		int left = panelLeft();
		int top = panelTop();
		int width = panelWidth();
		int height = panelHeight();

		graphics.fill(0, 0, this.width, this.height, 0xC0101010);
		graphics.fill(left, top, left + width, top + height, 0xF0141414);
		graphics.fill(left, top, left + width, top + 1, 0xFF3C3C3C);
		graphics.fill(left, top + height - 1, left + width, top + height, 0xFF3C3C3C);
		GuiText.text(graphics, this.font, "Music Player", left + 8, top + 7, 0xFFFFFFFF);

		renderNowPlaying(graphics);

		if (viewing != null) {
			String header = viewing.name() + " (" + tracks.size() + ")";
			GuiText.text(graphics, this.font, GuiText.trim(this.font, header, columnWidth() - 140),
					columnX() + 140, top + 35, 0xFF9BD9FF);
		}

		graphics.fill(columnX() + 4, listTop(), columnX() + columnWidth() - 4, listBottom(), 0x50000000);

		if (viewing != null) {
			if (tracks.isEmpty()) {
				GuiText.text(graphics, this.font, 				GuiText.trim(this.font, "Empty - add songs with +.", columnWidth() - 20),
						columnX() + 10, listTop() + 5, 0xFFAAAAAA);
			}
		} else {
			switch (tab) {
				case LIBRARY -> {
					if (tracks.isEmpty()) {
						int playlistCount = MusicConfig.get().playlists().size();
						int emptyY = listTop() + 5 + Math.max(0, playlistCount - scroll) * ROW_HEIGHT;

						if (emptyY < listBottom() - 10) {
							GuiText.text(graphics, this.font,
									GuiText.trim(this.font, "No matches.", columnWidth() - 20),
									columnX() + 10, emptyY, 0xFFAAAAAA);
						}
					}
				}
				case PLAYLISTS -> {
					if (MusicConfig.get().playlists().isEmpty()) {
						GuiText.text(graphics, this.font, GuiText.trim(this.font, "No playlists yet.", columnWidth() - 20),
								columnX() + 10, listTop() + 5, 0xFFAAAAAA);
					}
				}
				case IMPORT -> renderImportTab(graphics);
			}
		}

		String footer = status != null && System.currentTimeMillis() < statusUntil ? status : defaultFooter();
		String error = MusicController.get().lastError();

		if (error != null) {
			footer = "Audio error: " + error;
		}

		GuiText.text(graphics, this.font, GuiText.trim(this.font, footer, columnWidth() - 8),
				columnX() + 4, top + height - 17, 0xFF9A9A9A);

		if (playButton != null) {
			setLabel(playButton, switch (MusicController.get().state()) {
				case PLAYING -> "Pause";
				case PAUSED -> "Resume";
				case IDLE -> "Play";
			});
		}

		if (shuffleButton != null) {
			setLabel(shuffleButton, MusicConfig.get().isShuffle() ? "Shuffle: On" : "Shuffle: Off");
		}


		super.render(graphics, mouseX, mouseY, partialTick);
	}

	private void setLabel(Button button, String text) {
		if (!text.equals(button.getMessage().getString())) {
			button.setMessage(Component.literal(text));
		}
	}

	/** The left column: cover, song, time and seek bar. */
	private void renderNowPlaying(GuiGraphics graphics) {
		MusicController controller = MusicController.get();
		Track current = controller.current();
		Font font = this.font;
		int x = cardX();
		int y = cardY();
		int width = cardWidth();
		int height = cardHeight();
		int centre = x + width / 2;

		graphics.fill(x - 4, y - 4, x + width + 4, y + height, 0x40000000);

		int artWidth = artWidth();
		int artHeight = artHeight();
		CoverArtCache.Cover art = CoverArtCache.texture(current);

		if (art != null) {
			// Just the picture, at its own shape: no frame and no box behind it.
			CoverArtCache.draw(graphics, art, centre - artWidth / 2, artTop(), artWidth, artHeight);
		} else {
			// A square placeholder, whatever shape the song's cover would have been.
			int side = Math.min(artWidth, artHeight);
			int left = centre - side / 2;
			graphics.fill(left, artTop(), left + side, artTop() + side, 0x30FFFFFF);
			// A visible frame, so an empty cover box cannot be mistaken for a broken image.
			graphics.fill(left, artTop(), left + side, artTop() + 1, 0xFF555555);
			graphics.fill(left, artTop() + side - 1, left + side, artTop() + side, 0xFF555555);
			graphics.fill(left, artTop(), left + 1, artTop() + side, 0xFF555555);
			graphics.fill(left + side - 1, artTop(), left + side, artTop() + side, 0xFF555555);
			GuiText.centred(graphics, font, "NO ART", left + side / 2, artTop() + side / 2 - 4, 0xFFBBBBBB);
		}

		String title;
		int colour;

		if (current == null) {
			title = "Nothing Playing";
			colour = 0xFFAAAAAA;
		} else {
			// Just the name: the colour says whether it is playing, paused or stopped.
			title = current.name();
			colour = controller.state() == AudioEngine.State.PLAYING ? 0xFF7CFF7C : 0xFFFFD37C;
		}

		GuiText.drawMarqueeCentred(graphics, font, title, centre, titleY(), width - 8, colour,
				System.currentTimeMillis());

		long duration = controller.durationMillis();
		String time = GuiText.time(controller.positionMillis()) + (duration > 0 ? " / " + GuiText.time(duration) : "");
		GuiText.centred(graphics, font, time, centre, timeY(), 0xFFBBBBBB);
	}

	private void renderImportTab(GuiGraphics graphics) {
		int x = columnX() + 8;
		int y = listTop() + 4;
		int maxWidth = columnWidth() - 16;
		Font font = this.font;

		GuiText.text(graphics, font, "Your Music Folder", x, y, 0xFFFFFFFF);
		y += 12;
		GuiText.text(graphics, font, GuiText.trim(font, TrackLibrary.musicDir().toAbsolutePath().toString(), maxWidth),
				x, y, 0xFF9BD9FF);
		y += 14;

				y = wrapped(graphics, "Choose... opens the file window.", x, y, maxWidth, 0xFFFFFFFF);
		y = wrapped(graphics, "Plays .ogg, .wav and .mp3.", x, y, maxWidth, 0xFFFFFFFF);
		y = wrapped(graphics, "Drag files here, or paste a path above.", x, y, maxWidth, 0xFFAAAAAA);
		y = wrapped(graphics, "Use x on a song to delete it.", x, y, maxWidth, 0xFFAAAAAA);
		wrapped(graphics, "Songs: " + TrackLibrary.INSTANCE.customTracks().size() + " imported, "
				+ TrackLibrary.INSTANCE.gameTracks().size() + " game.", x, y, maxWidth, 0xFFAAAAAA);
	}

	/** Draws text wrapped to the column and returns the y for the next line. */
	private int wrapped(GuiGraphics graphics, String text, int x, int y, int maxWidth, int colour) {
		for (String line : GuiText.wrap(this.font, text, maxWidth)) {
			GuiText.text(graphics, this.font, line, x, y, colour);
			y += 10;
		}

		return y + 2;
	}

	private String defaultFooter() {
		if (viewing != null) {
			return "Click Plays  |  - Removes.";
		}

		return switch (tab) {
			case LIBRARY -> {
				Playlist target = MusicConfig.get().targetPlaylist();
				yield "+ Adds To: " + (target == null ? "Nothing" : target.name()) + "  |  x Deletes.";
			}
			case PLAYLISTS -> "Click Selects  |  Double Click Opens.";
			case IMPORT -> "Drag files here to import.";
		};
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount)) {
			return true;
		}

		if (mouseY < listTop() || mouseY > listBottom()) {
			return false;
		}

		scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.round(verticalAmount * 2.0D)));
		updateRows();
		return true;
	}

	private int panelWidth() {
		return Math.min(this.width - 16, 640);
	}

	private int panelHeight() {
		return Math.min(this.height - 8, 480);
	}

	private int panelLeft() {
		return (this.width - panelWidth()) / 2;
	}

	private int panelTop() {
		return (this.height - panelHeight()) / 2;
	}

	private int cardWidth() {
		return Math.min(260, Math.max(160, panelWidth() * 2 / 5));
	}

	private int cardX() {
		return panelLeft() + 8;
	}

	private int cardY() {
		return panelTop() + 30;
	}

	private int cardHeight() {
		return panelHeight() - 48;
	}

	private int cardBottom() {
		return cardY() + cardHeight();
	}

	private int artTop() {
		return cardY() + 8;
	}

	/** The cover fills the card's width, so it is as big as the card allows. */
	private int artWidth() {
		return Math.max(24, Math.min(cardWidth() - 8, 240));
	}

	/**
	 * Its height follows the picture's own shape, and never takes more of the card than
	 * the title, time, seek bar and three control rows leave free - otherwise the buttons
	 * underneath are pushed off the screen.
	 */
	private int artHeight() {
		int width = artWidth();
		int room = Math.max(24, cardHeight() - 124);
		CoverArtCache.Cover art = CoverArtCache.texture(MusicController.get().current());

		if (art == null || art.width() <= 0 || art.height() <= 0) {
			return Math.min(width, room);
		}

		int height = Math.max(24, Math.round(width * (float) art.height() / art.width()));
		return Math.min(height, room);
	}

	private int titleY() {
		return artTop() + artHeight() + 6;
	}

	private int timeY() {
		return titleY() + 11;
	}

	private int seekBarY() {
		return timeY() + 16;
	}

	private int transportY() {
		return seekBarY() + 14;
	}

	private int shuffleY() {
		return Math.max(transportY() + 30, cardBottom() - 18);
	}

	private int volumeY() {
		return shuffleY() - 22;
	}

	private int columnX() {
		return panelLeft() + cardWidth() + 16;
	}

	private int columnWidth() {
		return panelWidth() - cardWidth() - 24;
	}

	/** The list starts lower on the import tab to leave room for its buttons. */
	private int listTop() {
		boolean importControls = viewing == null && tab == Tab.IMPORT;
		return panelTop() + (importControls ? 98 : 78);
	}

	private int listBottom() {
		return panelTop() + panelHeight() - 26;
	}

	private int visibleRows() {
		return Math.max(1, (listBottom() - listTop()) / ROW_HEIGHT);
	}

	private static final class VolumeSlider extends AbstractSliderButton {
		private VolumeSlider(int x, int y, int width, int height, double value) {
			super(x, y, width, height, Component.empty(), value);
			this.updateMessage();
		}

		@Override
		protected void updateMessage() {
			this.setMessage(Component.literal("Volume " + Math.round(this.value * 100.0D) + "%"));
		}

		@Override
		protected void applyValue() {
			MusicController.get().setVolume((float) this.value);
		}
	}
}
