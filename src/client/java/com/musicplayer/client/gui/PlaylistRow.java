package com.musicplayer.client.gui;

import java.util.function.Consumer;

import com.musicplayer.config.MusicConfig;
import com.musicplayer.model.Playlist;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** One playlist: click to see what is in it, "Play" to start it, "Del" to remove it. */
public class PlaylistRow extends AbstractWidget {
	private final Consumer<Playlist> onPlay;
	private final Consumer<Playlist> onOpen;
	private final Consumer<Playlist> onSelect;
	private final Consumer<Playlist> onDelete;
	private Playlist playlist;
	/** While set, the Del button reads Sure? and the next click really deletes. */
	private long deleteArmedUntil;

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
		}

		this.playlist = playlist;
		this.visible = playlist != null;
		this.active = playlist != null;
	}

	private boolean armed() {
		return System.currentTimeMillis() < deleteArmedUntil;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		if (playlist == null) {
			return;
		}

		int right = getX() + getWidth();
		boolean hovered = mouseX >= getX() && mouseX < right && mouseY >= getY() && mouseY < getY() + getHeight();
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
		graphics.text(font, GuiText.trim(font, label, getWidth() - 86), getX() + 17, getY() + 5,
				isSelected ? 0xFF9BD9FF : 0xFFFFFFFF);
		boolean armed = armed();
		graphics.text(font, "Play", right - 62, getY() + 5, 0xFF70E070);
		graphics.text(font, armed ? "Sure?" : "Del", right - (armed ? 34 : 22), getY() + 5,
				armed ? 0xFFFFD37C : 0xFFFF7070);
	}

	@Override
	public boolean shouldTakeFocusAfterInteraction() {
		return false;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		setFocused(false);
		if (playlist == null) {
			return;
		}

		int right = getX() + getWidth();

		if (event.x() >= right - (armed() ? 34 : 24)) {
			if (armed()) {
				deleteArmedUntil = 0L;
				onDelete.accept(playlist);
			} else {
				deleteArmedUntil = System.currentTimeMillis() + 4000L;
			}
		} else if (event.x() >= right - 62) {
			onPlay.accept(playlist);
		} else if (doubleClick) {
			onOpen.accept(playlist);
		} else {
			// One click selects, so every + adds to this playlist; two clicks open it.
			onSelect.accept(playlist);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		// Playlist names are spoken by the screen title.
	}
}
