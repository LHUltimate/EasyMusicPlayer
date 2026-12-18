package com.musicplayer.client.audio;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import com.musicplayer.model.Track;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Chooses a decoder for a track based on where the audio lives. */
public final class TrackDecoders {
	private TrackDecoders() {
	}

	public static TrackSource source(Track track) {
		if (track.kind() == Track.Kind.GAME) {
			ResourceLocation id = track.resource();
			return () -> Minecraft.getInstance().getResourceManager().getResource(id)
					.orElseThrow(() -> new IOException("Sound file missing: " + id))
					.open();
		}

		Path file = track.file();
		return () -> Files.newInputStream(file);
	}

	public static TrackDecoder open(Track track) throws Exception {
		if (track.kind() == Track.Kind.GAME) {
			return new OggDecoder(source(track));
		}

		String name = track.file().getFileName().toString().toLowerCase(Locale.ROOT);

		if (name.endsWith(".mp3")) {
			return new Mp3Decoder(source(track), Files.size(track.file()));
		}

		if (name.endsWith(".wav")) {
			return new WavDecoder(track.file());
		}

		return new OggDecoder(source(track));
	}
}
