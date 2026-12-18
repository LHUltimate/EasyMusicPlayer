package com.musicplayer.client;

import com.musicplayer.client.art.CoverArtCache;
import com.musicplayer.client.gui.PauseMenuPlayer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Game-bus hooks: the per-tick housekeeping and the title / pause screen additions. */
@EventBusSubscriber(modid = MusicPlayerClient.MOD_ID, value = Dist.CLIENT)
public final class ClientEvents {
	private ClientEvents() {
	}

	@SubscribeEvent
	public static void onClientTick(ClientTickEvent.Post event) {
		// Cover art textures are built between frames, never while the GUI is drawing.
		CoverArtCache.flush();
	}

	@SubscribeEvent
	public static void onScreenInit(ScreenEvent.Init.Post event) {
		Screen screen = event.getScreen();

		if (screen instanceof TitleScreen) {
			if (!hasMusicButton(event)) {
				MusicPlayerClient.addMusicButton(event, screen, screen.width);
			}
		} else if (screen instanceof PauseScreen) {
			if (!hasMusicButton(event)) {
				PauseMenuPlayer.attach(Minecraft.getInstance(), event, screen, screen.width, screen.height);
			}
		}
	}

	/** True when an earlier pass already put our button on this screen. */
	private static boolean hasMusicButton(ScreenEvent.Init.Post event) {
		for (GuiEventListener listener : event.getListenersList()) {
			if (listener instanceof AbstractWidget widget
					&& MusicPlayerClient.BUTTON_TEXT.equals(widget.getMessage().getString())) {
				return true;
			}
		}

		return false;
	}
}
