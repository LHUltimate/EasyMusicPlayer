package com.musicplayer.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.musicplayer.client.gui.EqualizerWidget;
import com.musicplayer.client.gui.MusicScreen;
import com.musicplayer.client.gui.PauseMenuPlayer;
import com.musicplayer.config.MusicConfig;

import java.util.List;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class MusicPlayerClient implements ClientModInitializer {
	public static final String MOD_ID = "musicplayer";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static final String BUTTON_TEXT = "Music Player";

	@Override
	public void onInitializeClient() {
		MusicConfig.get();

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "now_playing"), MusicHud.INSTANCE);

		// Cover art textures are built between frames, never while the GUI is drawing.
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			com.musicplayer.client.art.CoverArtCache.flush();
			ensureTitleEntry(client);
		});

		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof TitleScreen) {
				addMusicButton(client, screen, scaledWidth);
			} else if (screen instanceof PauseScreen) {
				PauseMenuPlayer.attach(client, screen, scaledWidth, scaledHeight);
			}
		});

		LOGGER.info("Easy Music Player ready - look for the Music Player button on the title and pause screens");
	}

	/**
	 * The title screen is built during startup, so make sure our entry is there and fully
	 * opaque whatever else has happened to the menu since.
	 */
	private static void ensureTitleEntry(Minecraft client) {
		if (client == null || !(ScreensCompat.current(client) instanceof TitleScreen screen)) {
			return;
		}

		boolean button = false;
		boolean bars = false;

		for (AbstractWidget widget : List.copyOf(Screens.getWidgets(screen))) {
			if (widget instanceof EqualizerWidget) {
				bars = true;
			} else if (BUTTON_TEXT.equals(widget.getMessage().getString())) {
				button = true;
			}
		}

		if (!button) {
			addMusicButton(client, screen, screen.width);
			LOGGER.info("Added the Music Player button to the title screen");
		} else if (!bars) {
			Screens.getWidgets(screen).add(new EqualizerWidget(screen.width - 104 - 6 - 15, 9, 11, 14));
		}
	}

	private static void addMusicButton(Minecraft client, Screen screen, int scaledWidth) {
		int width = 104;
		int height = 20;
		int x = scaledWidth - width - 6;
		int y = 6;

		Screens.getWidgets(screen).add(Button.builder(Component.literal(BUTTON_TEXT),
				button -> ScreensCompat.setScreen(client, new MusicScreen(screen)))
				.bounds(x, y, width, height)
				.build());
		Screens.getWidgets(screen).add(new EqualizerWidget(x - 15, y + 3, 11, 14));
	}
}
