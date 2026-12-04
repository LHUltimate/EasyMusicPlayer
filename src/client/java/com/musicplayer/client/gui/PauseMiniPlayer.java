package com.musicplayer.client.gui;

import com.musicplayer.client.MusicController;
import com.musicplayer.client.art.CoverArtCache;
import com.musicplayer.model.Track;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * The whole pause-menu mini player in one widget, as wide as the Music Player
 * button: cover and song on top, a seek bar with a generous hit area, then
 * Prev / Pause / Next. Nothing overlaps it, so every click lands where it is drawn.
 */
public final class PauseMiniPlayer extends AbstractWidget {
	private static final int BUTTON_HEIGHT = 18;
	private static final int BUTTON_GAP = 2;

	private static final long DRAG_INTERVAL_MS = 90L;

	private boolean dragging;
	private long lastSeek;

	public PauseMiniPlayer(int x, int y, int width, int height) {
		super(x, y, width, height, Component.literal("Music player"));
	}

	private int barY() {
		return getY() + 30;
	}

	private int barLeft() {
		return getX() + 3;
	}

	private int barRight() {
		return getX() + getWidth() - 3;
	}

	private int buttonY() {
		return getY() + 40;
	}

	private int buttonWidth() {
		return (getWidth() - 6 - BUTTON_GAP * 2) / 3;
	}

	private int buttonX(int index) {
		return getX() + 3 + index * (buttonWidth() + BUTTON_GAP);
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		MusicController controller = MusicController.get();
		Track track = controller.current();
		Font font = Minecraft.getInstance().font;

		graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), 0xC8101010);
		graphics.fill(getX(), getY(), getX() + getWidth(), getY() + 1, 0xFF4A4A4A);
		graphics.fill(getX(), getY() + getHeight() - 1, getX() + getWidth(), getY() + getHeight(), 0xFF2A2A2A);

		int textX = getX() + 3;

		if (track == null) {
			graphics.text(font, "Nothing Playing", textX, getY() + 4, 0xFFAAAAAA);
		} else {
			CoverArtCache.Cover art = CoverArtCache.texture(track);

			if (art != null) {
				CoverArtCache.draw(graphics, art, getX() + 2, getY() + 2, 24);
				textX = getX() + 29;
			}

			int maxWidth = getX() + getWidth() - 4 - textX;
			// The whole name scrolls back and forth behind a clipping window, so every
			// letter is readable and the motion is a smooth pixel slide.
			GuiText.drawMarquee(graphics, font, track.name(), textX, getY() + 4, maxWidth, 0xFFFFFFFF,
					System.currentTimeMillis());

			long duration = controller.durationMillis();
			String time = GuiText.time(controller.positionMillis()) + (duration > 0 ? " / " + GuiText.time(duration) : "");
			graphics.text(font, GuiText.trim(font, time, maxWidth), textX, getY() + 15, 0xFF9A9A9A);
		}

		double fraction = controller.progressFraction();
		boolean known = controller.durationMillis() > 0L;
		int left = barLeft();
		int right = barRight();
		int top = barY();

		graphics.fill(left, top, right, top + 4, 0xFF303030);
		int filled = (int) (Math.max(0.0D, Math.min(1.0D, fraction)) * (right - left));

		if (filled > 0) {
			graphics.fill(left, top, left + filled, top + 4, known ? 0xFF59C2FF : 0xFF3A5A6A);
		}

		if (known) {
			graphics.fill(left + filled - 1, top - 2, left + filled + 3, top + 6, 0xFFFFFFFF);
		}

		String[] labels = {"<<", playLabel(controller), ">>"};

		for (int index = 0; index < 3; index++) {
			int x = buttonX(index);
			int y = buttonY();
			int width = buttonWidth();
			boolean hovered = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + BUTTON_HEIGHT;
			graphics.fill(x, y, x + width, y + BUTTON_HEIGHT, hovered ? 0xFF3A4A5A : 0xFF242424);
			graphics.fill(x, y, x + width, y + 1, hovered ? 0xFF6A8AA0 : 0xFF3C3C3C);
			graphics.centeredText(font, labels[index], x + width / 2, y + 5, 0xFFFFFFFF);
		}
	}

	private static String playLabel(MusicController controller) {
		return controller.state() == com.musicplayer.client.audio.AudioEngine.State.PLAYING ? "||" : ">";
	}

	/** Clicking must never focus the strip: the focus outline drew a big box over it. */
	@Override
	public boolean shouldTakeFocusAfterInteraction() {
		return false;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		setFocused(false);

		// Generous vertical band around the bar so a click meant for it cannot reach
		// the transport buttons below.
		if (event.y() >= barY() - 8 && event.y() <= barY() + 8) {
			if (MusicController.get().durationMillis() > 0L) {
				dragging = true;
				lastSeek = System.currentTimeMillis();
				// Seek on the press itself: release is not guaranteed to reach us.
				MusicController.get().seekToFraction(fractionAt(event.x()));
			}

			return;
		}

		if (event.y() < buttonY() || event.y() > buttonY() + BUTTON_HEIGHT) {
			return;
		}

		int index = (int) ((event.x() - (getX() + 3)) / (buttonWidth() + BUTTON_GAP));

		if (event.x() < getX() + 3 || index < 0 || index > 2) {
			return;
		}

		switch (index) {
			case 0 -> MusicController.get().previous();
			case 1 -> MusicController.get().togglePause();
			default -> MusicController.get().next();
		}
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
		if (!dragging || System.currentTimeMillis() - lastSeek < DRAG_INTERVAL_MS) {
			return;
		}

		lastSeek = System.currentTimeMillis();
		MusicController.get().seekToFraction(fractionAt(event.x()));
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		if (!dragging) {
			return;
		}

		dragging = false;
		MusicController.get().seekToFraction(fractionAt(event.x()));
	}

	private double fractionAt(double mouseX) {
		int width = Math.max(1, barRight() - barLeft());
		return Math.max(0.0D, Math.min(1.0D, (mouseX - barLeft()) / (double) width));
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		// The song name is spoken by the pause screen itself.
	}
}
