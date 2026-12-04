package com.musicplayer.client;

import com.musicplayer.client.art.CoverArtCache;
import com.musicplayer.client.gui.GuiText;
import com.musicplayer.config.MusicConfig;
import com.musicplayer.model.Track;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** Optional in-game overlay showing the current song and where it is up to. */
public final class MusicHud implements HudElement {
	public static final MusicHud INSTANCE = new MusicHud();

	private MusicHud() {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		render(graphics);
	}

	public static void render(GuiGraphicsExtractor graphics) {
		MusicConfig config = MusicConfig.get();
		MusicController controller = MusicController.get();
		Minecraft minecraft = Minecraft.getInstance();
		Track track = controller.current();

		if (!config.isPlayerEnabled() || !config.isHudEnabled() || track == null || minecraft == null
				|| minecraft.level == null || MusicUiState.anyScreenOpen()) {
			return;
		}

		Font font = minecraft.font;
		long duration = controller.durationMillis();
		int titleWidth = 200;
		String name = track.name();
		String time = GuiText.time(controller.positionMillis()) + (duration > 0 ? " / " + GuiText.time(duration) : "");
		CoverArtCache.Cover art = CoverArtCache.texture(track);

		int artSize = art == null ? 0 : 22;
		int padding = 4;
		int textWidth = Math.min(titleWidth, Math.max(font.width(name), font.width(time)));
		int boxWidth = padding * 2 + artSize + (artSize > 0 ? 4 : 0) + textWidth;
		int boxHeight = padding * 2 + 18;
		int margin = 4;

		int x;
		int y;

		switch (config.hudCorner()) {
			case 1 -> {
				x = graphics.guiWidth() - boxWidth - margin;
				y = margin;
			}
			case 2 -> {
				x = margin;
				y = graphics.guiHeight() - boxHeight - margin;
			}
			case 3 -> {
				x = graphics.guiWidth() - boxWidth - margin;
				y = graphics.guiHeight() - boxHeight - margin;
			}
			default -> {
				x = margin;
				y = margin;
			}
		}

		graphics.fill(x, y, x + boxWidth, y + boxHeight, 0x90000000);

		if (art != null) {
			CoverArtCache.draw(graphics, art, x + padding, y + padding, artSize);
		}

		int textX = x + padding + artSize + (artSize > 0 ? 4 : 0);
		GuiText.drawMarquee(graphics, font, name, textX, y + padding, textWidth, 0xFFFFFFFF,
				System.currentTimeMillis());
		graphics.text(font, time, textX, y + padding + 10, 0xFFBBBBBB);
	}
}
