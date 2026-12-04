package com.musicplayer.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** 26.1.x still keeps the open screen on Minecraft itself. Compiled into 26.1.x jars. */
public final class ScreensCompat {
	private ScreensCompat() {
	}

	public static void setScreen(Minecraft minecraft, Screen screen) {
		minecraft.setScreen(screen);
	}

	public static Screen current(Minecraft minecraft) {
		return minecraft.screen;
	}
}
