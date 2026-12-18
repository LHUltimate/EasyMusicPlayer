package com.musicplayer.client.gui;

import java.util.function.BooleanSupplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/**
 * A setting row that reads "Player   On" with the value in green when it is on and
 * red when it is off. It draws its own label so the colour can change.
 */
public class ToggleWidget extends AbstractWidget {
	private static final int ON_COLOUR = 0xFF6BE86B;
	private static final int OFF_COLOUR = 0xFFFF6B6B;

	private final String label;
	private final BooleanSupplier value;
	private final Runnable toggle;

	public ToggleWidget(String label, BooleanSupplier value, Runnable toggle, int x, int y, int width, int height) {
		super(x, y, width, height, Component.literal(label));
		this.label = label;
		this.value = value;
		this.toggle = toggle;
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		boolean hovered = isMouseOver(mouseX, mouseY);
		boolean on = value.getAsBoolean();
		Font font = Minecraft.getInstance().font;

		graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), hovered ? 0xFF35424E : 0xFF232323);
		graphics.fill(getX(), getY(), getX() + getWidth(), getY() + 1, hovered ? 0xFF7BA6C0 : 0xFF3C3C3C);
		graphics.fill(getX(), getY() + getHeight() - 1, getX() + getWidth(), getY() + getHeight(), 0xFF1A1A1A);
		GuiText.text(graphics, font, label, getX() + 6, getY() + (getHeight() - 8) / 2, 0xFFE6E6E6);

		String state = on ? "On" : "Off";
		GuiText.text(graphics, font, state, getX() + getWidth() - 6 - font.width(state), getY() + (getHeight() - 8) / 2,
				on ? ON_COLOUR : OFF_COLOUR);
	}

	@Override
	public void onClick(double mouseX, double mouseY) {
		setFocused(false);
		toggle.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
	}
}
