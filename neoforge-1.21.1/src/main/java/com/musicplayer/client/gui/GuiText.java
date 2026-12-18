package com.musicplayer.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Small shared text helpers for the player's screens. */
public final class GuiText {
	private GuiText() {
	}

	/** Plain flat text, no drop shadow, so it matches the rest of the player's look. */
	public static void text(GuiGraphics graphics, Font font, String text, int x, int y, int colour) {
		graphics.drawString(font, text, x, y, colour, false);
	}

	/** Flat text centred on {@code centreX}. */
	public static void centred(GuiGraphics graphics, Font font, String text, int centreX, int y, int colour) {
		graphics.drawString(font, text, centreX - font.width(text) / 2, y, colour, false);
	}

	public static String trim(Font font, String text, int maxWidth) {
		if (maxWidth <= 0) {
			return "";
		}

		if (font.width(text) <= maxWidth) {
			return text;
		}

		StringBuilder builder = new StringBuilder();

		for (char character : text.toCharArray()) {
			if (font.width(builder.toString() + character + "...") > maxWidth) {
				break;
			}

			builder.append(character);
		}

		return builder + "...";
	}

	/**
	 * Draws a name that is too long for its spot by scrolling the whole string back and
	 * forth behind a clipping window. Moving the real text by whole pixels keeps the
	 * motion smooth, and every character is shown at some point in the cycle.
	 */
	public static void drawMarquee(GuiGraphics graphics, Font font, String text, int x, int y, int maxWidth,
			int colour, long timeMs) {
		if (text == null || maxWidth <= 0) {
			return;
		}

		int width = font.width(text);

		if (width <= maxWidth) {
			text(graphics, font, text, x, y, colour);
			return;
		}

		int offset = (int) Math.round(Marquee.phase(timeMs) * (width - maxWidth));
		graphics.enableScissor(x, y, x + maxWidth, y + 9);
		text(graphics, font, text, x - offset, y, colour);
		graphics.disableScissor();
	}

	/** Splits text into lines that fit in {@code maxWidth}, breaking between words. */
	public static List<String> wrap(Font font, String text, int maxWidth) {
		List<String> lines = new ArrayList<>();

		if (text == null || text.isBlank() || maxWidth <= 0) {
			return lines;
		}

		StringBuilder line = new StringBuilder();

		for (String word : text.trim().split("\\s+")) {
			String candidate = line.length() == 0 ? word : line + " " + word;

			if (font.width(candidate) <= maxWidth) {
				line.setLength(0);
				line.append(candidate);
				continue;
			}

			if (line.length() > 0) {
				lines.add(line.toString());
				line.setLength(0);
			}

			if (font.width(word) <= maxWidth) {
				line.append(word);
			} else {
				lines.add(trim(font, word, maxWidth));
			}
		}

		if (line.length() > 0) {
			lines.add(line.toString());
		}

		return lines;
	}

	/** The same, for text centred on {@code centreX}. */
	public static void drawMarqueeCentred(GuiGraphics graphics, Font font, String text, int centreX, int y,
			int maxWidth, int colour, long timeMs) {
		if (text == null || maxWidth <= 0) {
			return;
		}

		int width = font.width(text);

		if (width <= maxWidth) {
			centred(graphics, font, text, centreX, y, colour);
			return;
		}

		int offset = (int) Math.round(Marquee.phase(timeMs) * (width - maxWidth));
		int left = centreX - maxWidth / 2;
		graphics.enableScissor(left, y, left + maxWidth, y + 9);
		centred(graphics, font, text, centreX - offset, y, colour);
		graphics.disableScissor();
	}

	public static String time(long millis) {
		long totalSeconds = Math.max(0L, millis) / 1000L;
		return String.format(Locale.ROOT, "%d:%02d", totalSeconds / 60L, totalSeconds % 60L);
	}
}
