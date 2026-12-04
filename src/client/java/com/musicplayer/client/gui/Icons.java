package com.musicplayer.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The little pictures next to songs and playlists. They are drawn from plain
 * rectangles on a 9x9 grid, so they grow with the row and need no font glyph.
 */
public final class Icons {
	private static final int GRID = 9;

	private Icons() {
	}

	/** A note: head, stem and flag. */
	public static void note(GuiGraphicsExtractor graphics, int x, int y, int size, int colour) {
		fillUnit(graphics, x, y, size, 1, 6, 5, 9, colour);
		fillUnit(graphics, x, y, size, 4, 1, 6, 8, colour);
		fillUnit(graphics, x, y, size, 6, 1, 9, 3, colour);
	}

	/** Three stacked lines: a playlist. */
	public static void playlist(GuiGraphicsExtractor graphics, int x, int y, int size, int colour) {
		fillUnit(graphics, x, y, size, 0, 1, 9, 2, colour);
		fillUnit(graphics, x, y, size, 0, 4, 9, 5, colour);
		fillUnit(graphics, x, y, size, 0, 7, 6, 8, colour);
	}

	private static void fillUnit(GuiGraphicsExtractor graphics, int x, int y, int size, int left, int top, int right,
			int bottom, int colour) {
		int x1 = x + left * size / GRID;
		int y1 = y + top * size / GRID;
		int x2 = Math.max(x1 + 1, x + right * size / GRID);
		int y2 = Math.max(y1 + 1, y + bottom * size / GRID);
		graphics.fill(x1, y1, x2, y2, colour);
	}
}
