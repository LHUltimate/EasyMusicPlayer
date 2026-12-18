package com.musicplayer.client.gui;

import com.musicplayer.client.MusicController;
import com.musicplayer.client.MusicUiState;
import com.musicplayer.client.TrackLibrary;
import com.musicplayer.config.MusicConfig;
import com.musicplayer.model.Track;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Options for the player itself and for the overlay. */
public class MusicSettingsScreen extends Screen {
	private static final String[] CORNERS = {"Top Left", "Top Right", "Bottom Left", "Bottom Right"};
	private static final int ROW_HEIGHT = 20;
	private static final int ROW_GAP = 6;
	private static final int ROWS = 7;

	private final Screen parent;
	private Button clearButton;
	/** While set, the next click on Clear All really deletes everything imported. */
	private long clearArmedUntil;

	public MusicSettingsScreen(Screen parent) {
		super(Component.literal("Music Settings"));
		this.parent = parent;
	}

	private int panelWidth() {
		return Math.min(this.width - 16, 260);
	}

	private int panelHeight() {
		return 262;
	}

	private int panelTop() {
		return this.height / 2 - panelHeight() / 2;
	}

	@Override
	protected void init() {
		MusicConfig config = MusicConfig.get();
		int buttonWidth = 220;
		int x = this.width / 2 - buttonWidth / 2;
		int y = panelTop() + 34;

		addRenderableWidget(new ToggleWidget("Music Player", config::isPlayerEnabled, () -> {
			MusicController.get().setPlayerEnabled(!config.isPlayerEnabled());
			rebuildWidgets();
		}, x, y, buttonWidth, ROW_HEIGHT));

		addRenderableWidget(new ToggleWidget("Loop Songs", config::isLoop, () -> {
			config.setLoop(!config.isLoop());
			config.save();
			rebuildWidgets();
		}, x, y + rowStep(), buttonWidth, ROW_HEIGHT));

		addRenderableWidget(new ToggleWidget("Shuffle", config::isShuffle, () -> {
			config.setShuffle(!config.isShuffle());
			config.save();
			rebuildWidgets();
		}, x, y + rowStep() * 2, buttonWidth, ROW_HEIGHT));

		addRenderableWidget(new ToggleWidget("Auto-Advance Songs", config::isAutoAdvance, () -> {
			config.setAutoAdvance(!config.isAutoAdvance());
			config.save();
			rebuildWidgets();
		}, x, y + rowStep() * 3, buttonWidth, ROW_HEIGHT));

		addRenderableWidget(new ToggleWidget("Now Playing Overlay", config::isHudEnabled, () -> {
			config.setHudEnabled(!config.isHudEnabled());
			config.save();
			rebuildWidgets();
		}, x, y + rowStep() * 4, buttonWidth, ROW_HEIGHT));

		addRenderableWidget(MusicButton.of("Overlay Position: " + CORNERS[config.hudCorner()], button -> {
			config.setHudCorner(config.hudCorner() + 1);
			config.save();
			rebuildWidgets();
		}, x, y + rowStep() * 5, buttonWidth, ROW_HEIGHT));

		addRenderableWidget(new ToggleWidget("Player Sounds", config::isSfxEnabled, () -> {
			config.setSfxEnabled(!config.isSfxEnabled());
			config.save();
			rebuildWidgets();
		}, x, y + rowStep() * 6, buttonWidth, ROW_HEIGHT));

		int footerY = y + rowStep() * ROWS + 4;
		addRenderableWidget(MusicButton.of("Done", button -> onClose(), x, footerY, 100, ROW_HEIGHT));
		clearButton = addRenderableWidget(MusicButton.of("Clear All", button -> clearCustomSongs(), x + 120,
				footerY, 100, ROW_HEIGHT));
	}

	/** Clear All asks once, then deletes every imported song. */
	private void clearCustomSongs() {
		long now = System.currentTimeMillis();

		if (now > clearArmedUntil) {
			clearArmedUntil = now + 5000L;
			return;
		}

		clearArmedUntil = 0L;
		Track playing = MusicController.get().current();

		if (playing != null && playing.kind() == Track.Kind.CUSTOM) {
			MusicController.get().stop();
		}

		TrackLibrary.INSTANCE.clearCustom();
	}

	private static int rowStep() {
		return ROW_HEIGHT + ROW_GAP;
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

	/** The screen draws its own dim backdrop, so vanilla's background is skipped. */
	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, 0xC0101010);

		int width = panelWidth();
		int height = panelHeight();
		int left = (this.width - width) / 2;
		int top = panelTop();

		graphics.fill(left, top, left + width, top + height, 0xF0141414);
		graphics.fill(left, top, left + width, top + 1, 0xFF3C3C3C);
		GuiText.centred(graphics, this.font, "Music Settings", left + width / 2, top + 14, 0xFFFFFFFF);
		GuiText.centred(graphics, this.font,
				GuiText.trim(this.font, "Off hands the music back to the game.", width - 8),
				left + width / 2, top + height - 13, 0xFF7A7A7A);

		if (clearButton != null) {
			clearButton.setMessage(Component.literal(
					System.currentTimeMillis() < clearArmedUntil ? "Sure?" : "Clear All"));
		}

		super.render(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public void onClose() {
		MusicConfig.get().save();
		Minecraft minecraft = this.minecraft;

		if (minecraft != null) {
			minecraft.setScreen(this.parent);
		}
	}
}
