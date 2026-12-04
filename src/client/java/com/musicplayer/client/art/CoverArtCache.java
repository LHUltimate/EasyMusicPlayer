package com.musicplayer.client.art;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.blaze3d.platform.NativeImage;
import com.musicplayer.config.MusicConfig;
import com.musicplayer.model.CoverArt;
import com.musicplayer.model.Track;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Turns cover art into a usable GUI texture, once per picture: the picture embedded
 * in an imported file, an image sitting next to it, or the album cover bundled with
 * the mod for the game's own soundtrack.
 */
public final class CoverArtCache {
	/** A ready cover texture together with the pixel size the GUI needs for blitting. */
	public record Cover(Identifier id, int width, int height) {
	}

	private static final Logger LOGGER = LoggerFactory.getLogger("musicplayer");
	/**
	 * Covers are shrunk to this size once, with a smooth filter, so that drawing them at
	 * GUI size stays sharp instead of turning into jagged pixels.
	 */
	private static final int MAX_SIZE = 768;
	private static final Map<String, Cover> TEXTURES = new HashMap<>();
	private static final Set<String> WITHOUT_ART = new HashSet<>();
	private static final Set<String> FAILED = new HashSet<>();
	private static final Set<String> DRAWN = new HashSet<>();
	private static final Set<String> DRAW_FAILURES = new HashSet<>();
	private static final String[] IMAGE_SUFFIXES = {".png", ".jpg", ".jpeg"};

	private CoverArtCache() {
	}

	/** The cover for a track if it is ready, or {@code null}. Never builds one. */
	public static Cover texture(Track track) {
		return track == null ? null : TEXTURES.get(keyFor(track));
	}

	/** Reads and uploads the cover for a track. Safe to call more than once. */
	public static void preload(Track track) {
		if (track == null) {
			return;
		}

		String key = keyFor(track);

		if (TEXTURES.containsKey(key) || WITHOUT_ART.contains(key) || FAILED.contains(key)) {
			return;
		}

		build(track, key);
	}

	/** Kept so the tick hook can call it; covers are built immediately now. */
	public static void flush() {
	}

	/** One texture per picture, so every game song on an album shares one upload. */
	private static String keyFor(Track track) {
		Identifier bundled = AlbumCovers.resourceFor(track);
		return bundled == null ? "track:" + track.id() : "album:" + bundled;
	}

	private static void build(Track track, String key) {
		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft == null) {
			return;
		}

		try {
			byte[] data = loadPicture(track);

			if (data == null || data.length == 0) {
				if (WITHOUT_ART.add(key)) {
					LOGGER.info("No album art for {}", track.name());
				}

				return;
			}

			NativeImage image = readImage(data);
			DynamicTexture texture = new DynamicTexture(() -> "musicplayer cover " + key, image);
			Identifier id = Identifier.fromNamespaceAndPath("musicplayer",
					"covers/" + Integer.toHexString(key.hashCode()));
			minecraft.getTextureManager().register(id, texture);
			TEXTURES.put(key, new Cover(id, image.getWidth(), image.getHeight()));
			LOGGER.info("Loaded {}x{} album art for {}", image.getWidth(), image.getHeight(), track.name());
		} catch (Throwable throwable) {
			FAILED.add(key);
			LOGGER.warn("Could not load album art for {}: {}", track.name(), throwable.toString());
		}
	}

	/** Where the picture comes from: bundled album art, embedded art, or a sidecar image. */
	private static byte[] loadPicture(Track track) {
		if (track.kind() == Track.Kind.GAME) {
			Identifier bundled = AlbumCovers.resourceFor(track);
			return bundled == null ? null : readBundled(bundled);
		}

		if (track.file() == null) {
			return null;
		}

		CoverArt.Artwork embedded = CoverArt.read(track.file());

		if (embedded != null && embedded.data().length > 0) {
			return embedded.data();
		}

		return readSidecar(track);
	}

	/**
	 * The album picture that ships inside the mod jar. It is read from the classpath
	 * directly, which is the one place it is guaranteed to be, and a copy is kept in the
	 * config folder so a broken jar can still fall back to it later.
	 */
	private static byte[] readBundled(Identifier bundled) {
		String path = bundled.getPath() + ".png";
		String fileName = path.startsWith("covers/") ? path.substring("covers/".length()) : path;
		Path cached = MusicConfig.configDir().resolve("covers").resolve(fileName);

		try {
			if (Files.isRegularFile(cached)) {
				return Files.readAllBytes(cached);
			}
		} catch (IOException exception) {
			LOGGER.warn("Could not read the cached cover {}: {}", fileName, exception.getMessage());
		}

		try (InputStream fromJar = CoverArtCache.class.getResourceAsStream("/assets/musicplayer/textures/" + path)) {
			if (fromJar == null) {
				LOGGER.warn("Bundled cover {} is missing from the mod jar", path);
				return null;
			}

			byte[] bytes = fromJar.readAllBytes();

			try {
				Files.createDirectories(cached.getParent());
				Files.write(cached, bytes);
			} catch (IOException exception) {
				LOGGER.warn("Could not cache the cover {}: {}", fileName, exception.getMessage());
			}

			return bytes;
		} catch (IOException exception) {
			LOGGER.warn("Could not read the bundled cover {}: {}", path, exception.getMessage());
			return null;
		}
	}

	/** An image next to the song with the same name, e.g. Song.mp3 + Song.png. */
	private static byte[] readSidecar(Track track) {
		String fileName = track.file().getFileName().toString();
		int dot = fileName.lastIndexOf('.');
		String base = dot > 0 ? fileName.substring(0, dot) : fileName;

		for (String suffix : IMAGE_SUFFIXES) {
			Path candidate = track.file().resolveSibling(base + suffix);

			if (Files.isRegularFile(candidate)) {
				try {
					return Files.readAllBytes(candidate);
				} catch (IOException exception) {
					LOGGER.warn("Could not read {}: {}", candidate.getFileName(), exception.getMessage());
				}
			}
		}

		return null;
	}

	/**
	 * Decodes the picture and shrinks it once, smoothly, to something the GUI can draw
	 * cleanly. The game's own decoder is the fallback for formats ImageIO cannot read.
	 */
	private static NativeImage readImage(byte[] data) throws IOException {
		BufferedImage buffered;

		try {
			buffered = ImageIO.read(new ByteArrayInputStream(data));
		} catch (Throwable throwable) {
			buffered = null;
		}

		if (buffered == null) {
			return NativeImage.read(new ByteArrayInputStream(data));
		}

		ByteArrayOutputStream png = new ByteArrayOutputStream();
		ImageIO.write(shrink(buffered), "png", png);
		return NativeImage.read(new ByteArrayInputStream(png.toByteArray()));
	}

	/** Halves the picture until it is nearly small enough, then scales once to the target. */
	private static BufferedImage shrink(BufferedImage source) {
		int width = source.getWidth();
		int height = source.getHeight();
		BufferedImage current = source;

		while (width > MAX_SIZE * 2 || height > MAX_SIZE * 2) {
			width = Math.max(1, width / 2);
			height = Math.max(1, height / 2);
			current = scaled(current, width, height);
		}

		if (width <= MAX_SIZE && height <= MAX_SIZE) {
			return current;
		}

		double factor = MAX_SIZE / (double) Math.max(width, height);
		return scaled(current, Math.max(1, (int) Math.round(width * factor)),
				Math.max(1, (int) Math.round(height * factor)));
	}

	private static BufferedImage scaled(BufferedImage source, int width, int height) {
		BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = target.createGraphics();
		graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		graphics.drawImage(source, 0, 0, width, height, null);
		graphics.dispose();
		return target;
	}

	/**
	 * Draws a cover inside the given box, keeping the picture's own proportions, so it is
	 * never stretched and never squashed. The 10 argument blit takes its source size from
	 * the destination size and would only sample a corner of the picture, hence the longer
	 * overload with the source region spelled out.
	 */
	public static void draw(GuiGraphicsExtractor graphics, Cover cover, int x, int y, int boxWidth, int boxHeight) {
		if (cover == null || boxWidth <= 0 || boxHeight <= 0) {
			return;
		}

		int drawWidth = boxWidth;
		int drawHeight = boxHeight;

		if (cover.width() > 0 && cover.height() > 0) {
			double scale = Math.min(boxWidth / (double) cover.width(), boxHeight / (double) cover.height());
			drawWidth = Math.max(1, (int) Math.round(cover.width() * scale));
			drawHeight = Math.max(1, (int) Math.round(cover.height() * scale));
		}

		int drawX = x + (boxWidth - drawWidth) / 2;
		int drawY = y + (boxHeight - drawHeight) / 2;

		if (DRAWN.add(cover.id().toString())) {
			net.minecraft.client.renderer.texture.AbstractTexture texture = Minecraft.getInstance() == null ? null
					: Minecraft.getInstance().getTextureManager().getTexture(cover.id());
			LOGGER.info("Drawing album art {} ({}x{}) at {},{} as {}x{}; texture={} view={} sampler={}", cover.id(),
					cover.width(), cover.height(), drawX, drawY, drawWidth, drawHeight,
					texture == null ? "missing" : texture.getClass().getSimpleName(),
					texture != null && texture.getTextureView() != null,
					texture != null && texture.getSampler() != null);
		}

		try {
			graphics.blit(RenderPipelines.GUI_TEXTURED, cover.id(), drawX, drawY, 0.0F, 0.0F, drawWidth, drawHeight,
					cover.width(), cover.height(), cover.width(), cover.height());
		} catch (Throwable throwable) {
			if (DRAW_FAILURES.add(cover.id().toString())) {
				LOGGER.warn("Could not draw album art {}: {}", cover.id(), throwable.toString());
			}
		}
	}

	/** Square version, for the small fixed-size spots. */
	public static void draw(GuiGraphicsExtractor graphics, Cover cover, int x, int y, int size) {
		draw(graphics, cover, x, y, size, size);
	}
}
