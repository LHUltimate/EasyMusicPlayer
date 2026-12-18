package com.musicplayer.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.musicplayer.client.MusicUiState;
import com.musicplayer.config.MusicConfig;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.sounds.SoundManager;

/**
 * Silences the click sound of widgets inside the player's own screens when the
 * "Player Sounds" setting is off, leaving every other sound in the game alone.
 */
@Mixin(AbstractWidget.class)
public abstract class AbstractWidgetSoundMixin {
	@Inject(method = "playDownSound", at = @At("HEAD"), cancellable = true)
	private void musicplayer$silenceOwnClicks(SoundManager soundManager, CallbackInfo info) {
		if (MusicUiState.anyScreenOpen() && !MusicConfig.get().isSfxEnabled()) {
			info.cancel();
		}
	}
}
