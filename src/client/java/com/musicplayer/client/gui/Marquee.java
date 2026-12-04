package com.musicplayer.client.gui;

/**
 * Ping-pong scroll timing for long song names: hold at the start, slide to the end,
 * hold again, slide back. Pure arithmetic so it can be checked without the game.
 */
public final class Marquee {
	/** How long the text rests at each end. */
	public static final long HOLD_MS = 1200L;
	/** How long one trip from one end to the other takes. */
	public static final long TRAVEL_MS = 2600L;

	private Marquee() {
	}

	/** Where the text sits, 0 at the start and 1 at the far end, for a given time. */
	public static double phase(long timeMs) {
		long cycle = (HOLD_MS + TRAVEL_MS) * 2L;
		long time = Math.floorMod(timeMs, cycle);

		if (time < HOLD_MS) {
			return 0.0D;
		}

		time -= HOLD_MS;

		if (time < TRAVEL_MS) {
			return time / (double) TRAVEL_MS;
		}

		time -= TRAVEL_MS;

		if (time < HOLD_MS) {
			return 1.0D;
		}

		time -= HOLD_MS;
		return 1.0D - time / (double) TRAVEL_MS;
	}
}
