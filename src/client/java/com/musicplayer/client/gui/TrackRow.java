package com.musicplayer.client.gui;

import java.util.function.Consumer;

import com.musicplayer.client.MusicController;
import com.musicplayer.config.MusicConfig;
import com.musicplayer.model.Track;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** One song in a list. Real widget, so vanilla handles the clicking. */
public class TrackRow extends AbstractWidget {
	public enum Action {
		/** "+" adds the song to the selected playlist. */
		ADD,
		/** "-" takes the song out of the playlist being viewed. */
		REMOVE
	}

	private final Consumer<Track> onPlay;
	private final Consumer<Track> onToggle;
	private final Consumer<Track> onAction;
	/** Only imported songs can be deleted, so this is null where that makes no sense. */
	private final Consumer<Track> onDelete;
	private final Action action;
	private Track track;
	/** While set, the x button reads Sure? and the next click really deletes the file. */
	private long deleteArmedUntil;

	public TrackRow(int x, int y, int width, int height, Action action, Consumer<Track> onPlay,
			Consumer<Track> onToggle, Consumer<Track> onAction, Consumer<Track> onDelete) {
		super(x, y, width, height, Component.empty());
		this.onPlay = onPlay;
		this.onToggle = onToggle;
		this.onAction = onAction;
		this.onDelete = onDelete;
		this.action = action;
		this.visible = false;
	}

	private boolean showDelete() {
		return onDelete != null && track != null && track.kind() == Track.Kind.CUSTOM;
	}

	private boolean armed() {
		return System.currentTimeMillis() < deleteArmedUntil;
	}

	public void setTrack(Track track) {
		if (this.track != track) {
			this.deleteArmedUntil = 0L;
		}

		this.track = track;
		this.visible = track != null;
		this.active = track != null;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		if (track == null) {
			return;
		}

		int right = getX() + getWidth();
		boolean hovered = mouseX >= getX() && mouseX < right && mouseY >= getY() && mouseY < getY() + getHeight();
		Track current = MusicController.get().current();
		boolean isCurrent = current != null && current.id().equals(track.id());
		boolean disabled = MusicConfig.get().isDisabled(track.id());

		if (isCurrent) {
			graphics.fill(getX(), getY(), right, getY() + getHeight(), 0x5040A0FF);
		} else if (hovered) {
			graphics.fill(getX(), getY(), right, getY() + getHeight(), 0x28FFFFFF);
		}

		Font font = Minecraft.getInstance().font;
		boolean delete = showDelete();
		String label = (isCurrent ? "> " : "") + track.name();
		Icons.note(graphics, getX() + 5, getY() + 4, 9, disabled ? 0xFF7A7A7A : isCurrent ? 0xFF9BD9FF : 0xFF7CFFB0);
		graphics.text(font, GuiText.trim(font, label, getWidth() - 17 - (delete ? 62 : 44)), getX() + 17, getY() + 5,
				disabled ? 0xFF7A7A7A : isCurrent ? 0xFF9BD9FF : 0xFFFFFFFF);

		if (delete && armed()) {
			// Ask first: the rest of the row's controls wait until the question is answered.
			graphics.text(font, "Sure?", right - 38, getY() + 5, 0xFFFFD37C);
			return;
		}

		graphics.text(font, disabled ? "[ ]" : "[x]", right - (delete ? 60 : 42), getY() + 5,
				disabled ? 0xFFFF7070 : 0xFF70E070);

		if (delete) {
			graphics.text(font, "x", right - 36, getY() + 5, 0xFFFF9B9B);
		}

		graphics.text(font, action == Action.ADD ? "+" : "-", right - 14, getY() + 5,
				action == Action.ADD ? 0xFF9BC6FF : 0xFFFF9B9B);
	}

	@Override
	public boolean shouldTakeFocusAfterInteraction() {
		return false;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		setFocused(false);
		if (track == null) {
			return;
		}

		int right = getX() + getWidth();
		boolean delete = showDelete();

		if (event.x() >= right - 20) {
			onAction.accept(track);
		} else if (delete && event.x() >= right - 40) {
			if (armed()) {
				deleteArmedUntil = 0L;
				onDelete.accept(track);
			} else {
				deleteArmedUntil = System.currentTimeMillis() + 4000L;
			}
		} else if (event.x() >= right - (delete ? 62 : 42)) {
			onToggle.accept(track);
		} else {
			onPlay.accept(track);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		// Song names are spoken by the screen title.
	}
}
