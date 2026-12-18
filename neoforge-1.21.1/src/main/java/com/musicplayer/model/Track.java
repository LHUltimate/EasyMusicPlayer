package com.musicplayer.model;

import java.nio.file.Path;
import java.util.Locale;

import net.minecraft.resources.ResourceLocation;

/**
 * A single playable song. Either a track shipped with the game (a .ogg under
 * {@code assets/<namespace>/sounds/...}) or a file the player imported.
 */
public record Track(String id, String name, Kind kind, ResourceLocation resource, Path file) {
	public enum Kind {
		GAME,
		CUSTOM
	}

	public static Track game(ResourceLocation resource) {
		return new Track("game:" + resource, prettyGameName(resource), Kind.GAME, resource, null);
	}

	public static Track custom(Path file) {
		String fileName = file.getFileName().toString();
		int dot = fileName.lastIndexOf('.');
		String base = dot > 0 ? fileName.substring(0, dot) : fileName;
		return new Track("file:" + fileName, base, Kind.CUSTOM, null, file);
	}

	private static String prettyGameName(ResourceLocation resource) {
		String path = resource.getPath();
		if (path.startsWith("sounds/")) {
			path = path.substring("sounds/".length());
		}
		if (path.endsWith(".ogg")) {
			path = path.substring(0, path.length() - 4);
		}

		String[] parts = path.split("/");
		String name = titleCase(parts[parts.length - 1]);

		// Just the song name: the folder it sits in ("Game", "Creative", "Records") is
		// noise on the player screen, so "Game - Sweden" is simply "Sweden" now.
		if (!"minecraft".equals(resource.getNamespace())) {
			return titleCase(resource.getNamespace()) + ": " + name;
		}

		return name;
	}

	private static String titleCase(String raw) {
		String cleaned = raw.replace('_', ' ').replace('-', ' ').trim();
		if (cleaned.isEmpty()) {
			return raw;
		}

		StringBuilder out = new StringBuilder();
		for (String word : cleaned.split(" ")) {
			if (word.isEmpty()) {
				continue;
			}
			if (out.length() > 0) {
				out.append(' ');
			}
			out.append(word.substring(0, 1).toUpperCase(Locale.ROOT));
			if (word.length() > 1) {
				out.append(word.substring(1).toLowerCase(Locale.ROOT));
			}
		}
		return out.toString();
	}
}
