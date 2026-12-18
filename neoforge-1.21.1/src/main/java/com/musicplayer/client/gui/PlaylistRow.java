package com.musicplayer.client.gui;

import java.util.function.Consumer;

import com.musicplayer.config.MusicConfig;
import com.musicplayer.model.Playlist;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** One playlist: click to see what is in it, "Play" to start it, "Del" to remove it. */
public class PlaylistRow extends AbstractWidget {
	/** Two clicks on the same playlist inside this time count as a double click. */
	private static final long DOUBLE_CLICK_MS = 400L;

	private final Consumer<Playlist> onPlay;
	private final Consumer<Playlist> onOpen;
	private final Consumer<Playlist> onSelect;
	private final Consumer<Playlist> onDelete;
	private Playlist playlist;
	/** While set, the Del button reads Sure? and the next click really deletes. */
	private long deleteArmedUntil;
	/** The playlist of the last plain click and when it happened, for double clicks. */
	private Playlist lastClickPlaylist;
	private long lastClickAt;

	public PlaylistRow(int x, int y, int width, int height, Consumer<Playlist> onPlay, Consumer<Playlist> onOpen,
			Consumer<Playlist> onSelect, Consumer<Playlist> onDelete) {
		super(x, y, width, height, Component.empty());
		this.onPlay = onPlay;
		this.onOpen = onOpen;
		this.onSelect = onSelect;
		this.onDelete = onDelete;
		this.visible = false;
	}

	public void setPlaylist(Playlist playlist) {
		if (this.playlist != playlist) {
			this.deleteArmedUntil = 0L;
			this.lastClickPlaylist = null;
		}

		this.playlist = playlist;
		this.visible = playlist != null;
		this.active = playlist != null;
	}

	private boolean armed() {
		return System.currentTimeMillis() < deleteArmedUntil;
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (playlist == null) {
			return;
		}

		int right = getX() + getWidth();
		boolean hovered = isMouseOver(mouseX, mouseY);
		String selected = MusicConfig.get().selectedPlaylist();
		boolean isSelected = playlist.name().equalsIgnoreCase(selected);

		if (isSelected) {
			graphics.fill(getX(), getY(), right, getY() + getHeight(), 0x5040A0FF);
		} else if (hovered) {
			graphics.fill(getX(), getY(), right, getY() + getHeight(), 0x28FFFFFF);
		}

		Font font = Minecraft.getInstance().font;
		String label = (isSelected ? "> " : "") + playlist.name() + " (" + playlist.size() + ")";
		Icons.playlist(graphics, getX() + 5, getY() + 4, 9, isSelected ? 0xFF9BD9FF : 0xFF7CFFB0);
		GuiText.text(graphics, font, GuiText.trim(font, label, getWidth() - 86), getX() + 17, getY() + 5,
				isSelected ? 0xFF9BD9FF : 0xFFFFFFFF);
		boolean armed = armed();
		GuiText.text(graphics, font, "Play", right - 62, getY() + 5, 0xFF70E070);
		GuiText.text(graphics, font, armed ? "Sure?" : "Del", right - (armed ? 34 : 22), getY() + 5,
				armed ? 0xFFFFD37C : 0xFFFF7070);
	}

	@Override
	public void onClick(double mouseX, double mouseY) {
		setFocused(false);
		if (playlist == null) {
			return;
		}

		int right = getX() + getWidth();

		if (mouseX >= right - (armed() ? 34 : 24)) {
			if (armed()) {
				deleteArmedUntil = 0L;
				onDelete.accept(playlist);
			} else {
				deleteArmedUntil = System.currentTimeMillis() + 4000L;
			}
		} else if (mouseX >= right - 62) {
			onPlay.accept(playlist);
		} else {
			long now = System.currentTimeMillis();
			boolean doubleClick = playlist == lastClickPlaylist && now - lastClickAt <= DOUBLE_CLICK_MS;

			if (doubleClick) {
				lastClickPlaylist = null;
				onOpen.accept(playlist);
			} else {
				// One click selects, so every + adds to this playlist; two clicks open it.
				lastClickPlaylist = playlist;
				lastClickAt = now;
				onSelect.accept(playlist);
			}
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		// Playlist names are spoken by the screen title.
	}
}
