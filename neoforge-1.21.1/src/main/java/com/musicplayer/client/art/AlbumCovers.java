package com.musicplayer.client.art;

import com.musicplayer.model.Track;

import net.minecraft.resources.ResourceLocation;

/**
 * Album covers for the game's soundtrack, bundled with the mod: everything on
 * Volume Alpha shows album1.png and everything on Volume Beta shows album2.png.
 * Any other game song (newer tracks, menu music) uses the Volume Beta cover, so
 * the soundtrack never shows an empty placeholder. Imported songs are untouched.
 */
public final class AlbumCovers {
	// Texture ids without the .png suffix: the file sits at
	// assets/musicplayer/textures/covers/album1.png and is read from the jar directly.
	public static final ResourceLocation ALBUM_1 = ResourceLocation.fromNamespaceAndPath("musicplayer", "covers/album1");
	public static final ResourceLocation ALBUM_2 = ResourceLocation.fromNamespaceAndPath("musicplayer", "covers/album2");

	private AlbumCovers() {
	}

	/** The bundled cover for a game song, or {@code null} when it has none. */
	public static ResourceLocation resourceFor(Track track) {
		if (track == null || track.kind() != Track.Kind.GAME) {
			return null;
		}

		return switch (AlbumNames.albumFor(track.name())) {
			case 1 -> ALBUM_1;
			// Anything else from the game (newer tracks, menu music) still gets the
			// Volume Beta cover rather than an empty placeholder.
			default -> ALBUM_2;
		};
	}
}
