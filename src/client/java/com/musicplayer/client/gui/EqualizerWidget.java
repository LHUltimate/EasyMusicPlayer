package com.musicplayer.client.gui;

import com.musicplayer.client.MusicController;
import com.musicplayer.client.audio.AudioEngine;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The little bouncing bars next to the Music button. Animates while a song plays
 * and sits flat when paused, so it doubles as a "something is playing" indicator.
 * It never swallows clicks - the button underneath keeps working.
 */
public class EqualizerWidget extends AbstractWidget {
	private static final int BARS = 3;

	public EqualizerWidget(int x, int y, int width, int height) {
		super(x, y, width, height, Component.empty());
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		boolean playing = MusicController.get().state() == AudioEngine.State.PLAYING;
		double time = System.currentTimeMillis() / 190.0D;
		// Fade with the menu, so the bars appear together with the button, not before it.
		int fade = Math.round(Math.max(0.0F, Math.min(1.0F, getAlpha())) * 255.0F) << 24;
		int barWidth = 3;
		int gap = 2;
		int baseY = getY() + getHeight() - 1;
		int maxHeight = Math.max(3, getHeight() - 2);

		for (int index = 0; index < BARS; index++) {
			int height;

			if (playing) {
				double wave = Math.sin(time + index * 2.1D);
				height = 3 + (int) (Math.abs(wave) * (maxHeight - 3));
			} else {
				height = 3;
			}

			int barX = getX() + index * (barWidth + gap);
			graphics.fill(barX, baseY - height, barX + barWidth, baseY, fade | (playing ? 0x7CFF7C : 0x8A8A8A));
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return false;
	}

	@Override
	public boolean shouldTakeFocusAfterInteraction() {
		return false;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
	}
}
