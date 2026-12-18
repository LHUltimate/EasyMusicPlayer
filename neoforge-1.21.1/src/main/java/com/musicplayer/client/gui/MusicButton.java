package com.musicplayer.client.gui;

import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * Vanilla buttons for the player's screens. The click sound is muted centrally by
 * {@code AbstractWidgetSoundMixin}, so the vanilla look and hover state stay intact.
 */
public final class MusicButton {
	private MusicButton() {
	}

	public static Button of(String label, Button.OnPress onPress, int x, int y, int width, int height) {
		return Button.builder(Component.literal(label), onPress).bounds(x, y, width, height).build();
	}
}
