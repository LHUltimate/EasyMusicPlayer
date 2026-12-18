package com.musicplayer.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.musicplayer.client.gui.EqualizerWidget;
import com.musicplayer.client.gui.MusicScreen;
import com.musicplayer.config.MusicConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

@Mod(value = MusicPlayerClient.MOD_ID, dist = Dist.CLIENT)
public class MusicPlayerClient {
	public static final String MOD_ID = "musicplayer";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	public static final String BUTTON_TEXT = "Music Player";
	private static final ResourceLocation NOW_PLAYING_LAYER = ResourceLocation.fromNamespaceAndPath(MOD_ID,
			"now_playing");

	public MusicPlayerClient(IEventBus modBus, ModContainer container) {
		MusicConfig.get();
		modBus.addListener(this::onRegisterGuiLayers);
		LOGGER.info("Easy Music Player ready - look for the Music Player button on the title and pause screens");
	}

	/** The now-playing overlay goes above every vanilla HUD layer. */
	private void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
		event.registerAboveAll(NOW_PLAYING_LAYER, MusicHud::render);
	}

	/** Puts the Music Player button and its little equalizer on a screen. */
	public static void addMusicButton(ScreenEvent.Init.Post event, Screen screen, int scaledWidth) {
		int width = 104;
		int height = 20;
		int x = scaledWidth - width - 6;
		int y = 6;

		event.addListener(Button.builder(Component.literal(BUTTON_TEXT),
				button -> Minecraft.getInstance().setScreen(new MusicScreen(screen)))
				.bounds(x, y, width, height)
				.build());
		event.addListener(new EqualizerWidget(x - 15, y + 3, 11, 14));
	}
}
