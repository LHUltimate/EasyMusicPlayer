package com.musicplayer.client.gui;

import com.musicplayer.client.MusicController;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Draggable progress bar. Every interaction seeks straight away, because the game
 * only forwards mouse-release to the focused widget and this one refuses focus.
 */
public class SeekBar extends AbstractWidget {
	private static final long DRAG_INTERVAL_MS = 90L;

	private boolean dragging;
	private long lastSeek;

	public SeekBar(int x, int y, int width, int height) {
		super(x, y, width, height, Component.empty());
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		MusicController controller = MusicController.get();
		double fraction = controller.progressFraction();
		boolean known = controller.durationMillis() > 0L;
		boolean hovered = mouseX >= getX() && mouseX < getX() + getWidth() && mouseY >= getY()
				&& mouseY < getY() + getHeight();

		int barTop = getY() + getHeight() / 2 - 2;
		int barBottom = barTop + 4;
		graphics.fill(getX(), barTop, getX() + getWidth(), barBottom, 0xFF2A2A2A);

		int filled = (int) (Math.max(0.0D, Math.min(1.0D, fraction)) * getWidth());

		if (filled > 0) {
			graphics.fill(getX(), barTop, getX() + filled, barBottom, known ? 0xFF59C2FF : 0xFF3A5A6A);
		}

		if (known) {
			int knobX = getX() + filled;
			int knobHalf = hovered || dragging ? 3 : 2;
			graphics.fill(knobX - knobHalf, barTop - knobHalf, knobX + knobHalf + 1, barBottom + knobHalf, 0xFFFFFFFF);
		}
	}

	/** A dragged bar must not take focus: focus draws an outline over the whole bar. */
	@Override
	public boolean shouldTakeFocusAfterInteraction() {
		return false;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		setFocused(false);

		if (MusicController.get().durationMillis() <= 0L) {
			return;
		}

		dragging = true;
		lastSeek = System.currentTimeMillis();
		MusicController.get().seekToFraction(fractionAt(event.x()));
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
		if (getWidth() <= 0) {
			return 0.0D;
		}

		return Math.max(0.0D, Math.min(1.0D, (mouseX - getX()) / (double) getWidth()));
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		// Progress is spoken by the screen itself.
	}
}
