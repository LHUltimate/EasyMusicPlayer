package com.musicplayer.client.gui;

import com.musicplayer.client.MusicController;
import com.musicplayer.client.ScreensCompat;
import com.musicplayer.config.MusicConfig;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Adds the Music Player entry and a compact mini player to the pause menu.
 * The mini player sits in the free space under the button so it never covers the
 * vanilla menu entries.
 */
public final class PauseMenuPlayer {
	private static final int BUTTON_WIDTH = 104;
	private static final int BUTTON_HEIGHT = 20;
	private static final int PLAYER_WIDTH = 104;
	private static final int PLAYER_HEIGHT = 62;

	private PauseMenuPlayer() {
	}

	public static void attach(Minecraft client, Screen screen, int scaledWidth, int scaledHeight) {
		int buttonX = scaledWidth - BUTTON_WIDTH - 6;
		int buttonY = 6;

		Screens.getWidgets(screen).add(MusicButton.of("Music Player",
				button -> ScreensCompat.setScreen(client, new MusicScreen(screen)),
				buttonX, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT));
		Screens.getWidgets(screen).add(new EqualizerWidget(buttonX - 15, buttonY + 3, 11, 14));

		// Wider than the button, so a long song name has room; it grows leftwards and
		// never runs off a narrow window.
		int playerWidth = Math.min(PLAYER_WIDTH, scaledWidth - 12);
		int playerX = Math.max(4, scaledWidth - 6 - playerWidth);
		int playerY = buttonY + BUTTON_HEIGHT + 3;

		if (MusicConfig.get().isPlayerEnabled()) {
			Screens.getWidgets(screen).add(new PauseMiniPlayer(playerX, playerY, playerWidth, PLAYER_HEIGHT));
		}

		MusicController.get().clearError();
	}
}
