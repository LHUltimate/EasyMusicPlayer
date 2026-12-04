package com.musicplayer.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.musicplayer.client.MusicController;
import com.musicplayer.config.MusicConfig;

import net.minecraft.client.sounds.MusicManager;

/**
 * Silences vanilla background music while the player is playing something of their
 * own. With the player switched off this does nothing at all, so the game's music
 * behaves exactly as it normally would.
 */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {
	@Unique
	private boolean musicplayer$silenced;

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void musicplayer$silenceVanillaMusic(CallbackInfo info) {
		if (!MusicConfig.get().isPlayerEnabled() || !MusicController.get().isActive()) {
			musicplayer$silenced = false;
			return;
		}

		if (!musicplayer$silenced) {
			((MusicManager) (Object) this).stopPlaying();
			musicplayer$silenced = true;
		}

		info.cancel();
	}
}
