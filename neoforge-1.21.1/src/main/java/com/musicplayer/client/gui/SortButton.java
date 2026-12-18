package com.musicplayer.client.gui;

import com.musicplayer.config.MusicConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/**
 * A small square button that cycles the library order: A-Z, Z-A, newest first,
 * oldest first. The label is the current order, so there is no menu to open.
 */
public class SortButton extends AbstractWidget {
	private static final String[] LABELS = {"AZ", "ZA", "New", "Old"};

	private final Runnable onCycle;

	public SortButton(int x, int y, int size, Runnable onCycle) {
		super(x, y, size, size, Component.literal("Sort Order"));
		this.onCycle = onCycle;
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		boolean hovered = isMouseOver(mouseX, mouseY);

		graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), hovered ? 0xFF35424E : 0xFF232323);
		graphics.fill(getX(), getY(), getX() + getWidth(), getY() + 1, hovered ? 0xFF7BA6C0 : 0xFF3C3C3C);
		graphics.fill(getX(), getY() + getHeight() - 1, getX() + getWidth(), getY() + getHeight(), 0xFF1A1A1A);

		String label = LABELS[MusicConfig.get().sortMode()];
		Font font = Minecraft.getInstance().font;
		GuiText.centred(graphics, font, label, getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, 0xFFE6E6E6);
	}

	@Override
	public void onClick(double mouseX, double mouseY) {
		setFocused(false);
		onCycle.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		// The order is spoken by the screen's footer.
	}
}
