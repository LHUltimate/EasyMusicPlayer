package com.musicplayer.client.art;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * Which of the two bundled soundtrack covers a song belongs to. Pure string work,
 * with no game classes, so it can be tested on its own.
 */
public final class AlbumNames {
	/** Volume Alpha, in the order the album itself plays. */
	private static final List<String> ALPHA = List.of(
			"key", "door", "subwooferlullaby", "death", "livingmice", "moogcity", "haggstrom", "minecraft",
			"oxygene", "equinoxe", "miceonvenus", "dryhands", "wethands", "clark", "chris", "thirteen", "excuse",
			"sweden", "cat", "dog", "danny", "beginning", "droopylikesricochet", "droopylikesyourface");

	/** Volume Beta, in the order the album itself plays. */
	private static final List<String> BETA = List.of(
			"ki", "alpha", "deadvoxel", "blindspots", "flake", "moogcity2", "concretehalls", "biomefest", "mutation",
			"hauntmuskie", "warmth", "floatingtrees", "ariamath", "kyoto", "balladofthecats", "taswell", "beginning2",
			"dreiton", "theend", "chirp", "wait", "mellohi", "stal", "strad", "eleven", "ward", "mall", "blocks", "far",
			"intro");

	private AlbumNames() {
	}

	/** Position of a song on its album, or -1 when it is on neither. */
	public static int albumOrder(String trackName) {
		String key = matchKey(trackName);
		int alpha = ALPHA.indexOf(key);

		if (alpha >= 0) {
			return alpha;
		}

		return BETA.indexOf(key);
	}

	/** 1 for Volume Alpha, 2 for Volume Beta, 0 when the song is on neither. */
	public static int albumFor(String trackName) {
		String key = matchKey(trackName);

		if (ALPHA.contains(key)) {
			return 1;
		}

		if (BETA.contains(key)) {
			return 2;
		}

		return 0;
	}

	/** "Records - Cat" becomes "cat", "Oxygène" becomes "oxygene". */
	public static String matchKey(String name) {
		if (name == null) {
			return "";
		}

		String plain = name;
		int dash = plain.lastIndexOf(" - ");

		if (dash >= 0) {
			plain = plain.substring(dash + 3);
		}

		int colon = plain.lastIndexOf(": ");

		if (colon >= 0) {
			plain = plain.substring(colon + 2);
		}

		return normalize(plain);
	}

	public static String normalize(String text) {
		String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD).toLowerCase(Locale.ROOT);
		StringBuilder builder = new StringBuilder(decomposed.length());

		for (int index = 0; index < decomposed.length(); index++) {
			char character = decomposed.charAt(index);

			if (character >= 'a' && character <= 'z') {
				builder.append(character);
			} else if (character >= '0' && character <= '9') {
				builder.append(character);
			}
		}

		return builder.toString();
	}
}
