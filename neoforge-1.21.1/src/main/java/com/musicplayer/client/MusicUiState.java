package com.musicplayer.client;

/** Tracks whether one of our own screens is open, so the overlay never draws under it. */
public final class MusicUiState {
	private static int openScreens;

	private MusicUiState() {
	}

	public static void opened() {
		openScreens++;
	}

	public static void closed() {
		if (openScreens > 0) {
			openScreens--;
		}
	}

	public static boolean anyScreenOpen() {
		return openScreens > 0;
	}
}
