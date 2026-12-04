package com.musicplayer.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** 26.2 and newer keep the open screen on Gui. Compiled into the 26.2/26.3 jars. */
public final class ScreensCompat {
	private ScreensCompat() {
	}

	public static void setScreen(Minecraft minecraft, Screen screen) {
		minecraft.gui.setScreen(screen);
	}

	public static Screen current(Minecraft minecraft) {
		return minecraft.gui.screen();
	}
}
