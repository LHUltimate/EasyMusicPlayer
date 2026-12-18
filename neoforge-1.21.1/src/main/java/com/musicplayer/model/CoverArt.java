package com.musicplayer.model;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;

/** Pulls the embedded cover picture out of an .mp3 (ID3 APIC) or .ogg (Vorbis METADATA_BLOCK_PICTURE). */
public final class CoverArt {
	public record Artwork(byte[] data) {
	}

	private CoverArt() {
	}

	public static Artwork read(Path file) {
		String name = file.getFileName().toString().toLowerCase(Locale.ROOT);

		try {
			if (name.endsWith(".mp3")) {
				byte[] data = readId3(file);
				return data == null ? null : new Artwork(data);
			}

			if (name.endsWith(".ogg")) {
				byte[] data = readVorbis(file);
				return data == null ? null : new Artwork(data);
			}
		} catch (Exception ignored) {
			// A broken tag should never stop the song from playing.
		}

		return null;
	}

	private static byte[] readId3(Path file) throws IOException {
		byte[] head;
		try (InputStream input = Files.newInputStream(file)) {
			head = input.readNBytes(10);
		}

		if (head.length < 10 || head[0] != 'I' || head[1] != 'D' || head[2] != '3') {
			return null;
		}

		int major = head[3] & 0xFF;
		int flags = head[5] & 0xFF;
		int tagSize = syncSafe(head, 6);

		byte[] tag;
		try (InputStream input = Files.newInputStream(file)) {
			tag = input.readNBytes(Math.min(tagSize + 10, 8 * 1024 * 1024));
		}

		if ((flags & 0x80) != 0 && major <= 3) {
			// Unsynchronised tag: every 0xFF 0x00 pair stands for a single 0xFF.
			tag = deUnsynchronise(tag);
		}

		int position = 10;

		if (major == 3 && (flags & 0x40) != 0) {
			position += 4 + beInt(tag, position);
		} else if (major == 4 && (flags & 0x40) != 0) {
			position += syncSafe(tag, position);
		}

		int headerSize = major <= 2 ? 6 : 10;

		while (position + headerSize <= tag.length) {
			String id = new String(tag, position, major <= 2 ? 3 : 4, StandardCharsets.ISO_8859_1);

			if (!id.matches(major <= 2 ? "[A-Z0-9]{3}" : "[A-Z0-9]{4}")) {
				break;
			}

			int frameSize = major <= 2
					? ((tag[position + 3] & 0xFF) << 16) | ((tag[position + 4] & 0xFF) << 8) | (tag[position + 5] & 0xFF)
					: major >= 4 ? syncSafe(tag, position + 4) : beInt(tag, position + 4);

			if (frameSize <= 0 || position + headerSize + frameSize > tag.length) {
				break;
			}

			if (id.equals("APIC") || id.equals("PIC")) {
				int start = findImageStart(tag, position + headerSize, position + headerSize + frameSize);

				if (start >= 0) {
					return Arrays.copyOfRange(tag, start, position + headerSize + frameSize);
				}

				return null;
			}

			position += headerSize + frameSize;
		}

		return null;
	}

	private static byte[] readVorbis(Path file) throws IOException {
		try (InputStream input = Files.newInputStream(file)) {
			OggPackets packets = new OggPackets(input);
			packets.next(); // identification header
			byte[] comment = packets.next();

			if (comment == null || comment.length < 7 || comment[0] != 3) {
				return null;
			}

			int position = 7;
			int vendorLength = leInt(comment, position);
			position += 4 + vendorLength;

			if (position + 4 > comment.length) {
				return null;
			}

			int count = leInt(comment, position);
			position += 4;

			for (int index = 0; index < count && position + 4 <= comment.length; index++) {
				int length = leInt(comment, position);
				position += 4;

				if (length < 0 || position + length > comment.length) {
					return null;
				}

				String entry = new String(comment, position, length, StandardCharsets.UTF_8);
				position += length;

				if (entry.startsWith("METADATA_BLOCK_PICTURE=")) {
					return fromFlacPicture(Base64.getDecoder().decode(entry.substring("METADATA_BLOCK_PICTURE=".length())));
				}
			}
		}

		return null;
	}

	private static byte[] fromFlacPicture(byte[] picture) {
		if (picture.length < 32) {
			return null;
		}

		int position = 4;
		int mimeLength = beInt(picture, position);
		position += 4 + Math.max(0, mimeLength);
		int descriptionLength = beInt(picture, position);
		position += 4 + Math.max(0, descriptionLength);
		position += 16;

		if (position + 4 > picture.length) {
			return null;
		}

		int dataLength = beInt(picture, position);
		position += 4;

		if (dataLength <= 0 || position + dataLength > picture.length) {
			return null;
		}

		return Arrays.copyOfRange(picture, position, position + dataLength);
	}

	private static byte[] deUnsynchronise(byte[] data) {
		ByteArrayOutputStream out = new ByteArrayOutputStream(data.length);

		for (int index = 0; index < data.length; index++) {
			out.write(data[index]);

			if ((data[index] & 0xFF) == 0xFF && index + 1 < data.length && data[index + 1] == 0) {
				index++;
			}
		}

		return out.toByteArray();
	}

	private static int findImageStart(byte[] data, int from, int to) {
		for (int index = from; index < to - 3; index++) {
			if ((data[index] & 0xFF) == 0xFF && (data[index + 1] & 0xFF) == 0xD8 && (data[index + 2] & 0xFF) == 0xFF) {
				return index;
			}

			if ((data[index] & 0xFF) == 0x89 && data[index + 1] == 'P' && data[index + 2] == 'N' && data[index + 3] == 'G') {
				return index;
			}

			if (data[index] == 'G' && data[index + 1] == 'I' && data[index + 2] == 'F' && data[index + 3] == '8') {
				return index;
			}
		}

		return -1;
	}

	private static int syncSafe(byte[] data, int offset) {
		return ((data[offset] & 0x7F) << 21) | ((data[offset + 1] & 0x7F) << 14) | ((data[offset + 2] & 0x7F) << 7) | (data[offset + 3] & 0x7F);
	}

	private static int beInt(byte[] data, int offset) {
		if (offset + 4 > data.length) {
			return -1;
		}

		return ((data[offset] & 0xFF) << 24) | ((data[offset + 1] & 0xFF) << 16) | ((data[offset + 2] & 0xFF) << 8) | (data[offset + 3] & 0xFF);
	}

	private static int leInt(byte[] data, int offset) {
		if (offset + 4 > data.length) {
			return -1;
		}

		return (data[offset] & 0xFF) | ((data[offset + 1] & 0xFF) << 8) | ((data[offset + 2] & 0xFF) << 16) | ((data[offset + 3] & 0xFF) << 24);
	}

	/** Reads Ogg pages and hands out complete packets, so header packets can be inspected safely. */
	private static final class OggPackets {
		private final InputStream input;
		private byte[] segments = new byte[0];
		private int segmentIndex;
		private int segmentCount;

		private OggPackets(InputStream input) {
			this.input = input;
		}

		private byte[] next() throws IOException {
			ByteArrayOutputStream packet = new ByteArrayOutputStream();

			while (true) {
				if (segmentCount == 0) {
					if (!readPage()) {
						return packet.size() > 0 ? packet.toByteArray() : null;
					}
				}

				int length = segments[segmentIndex++] & 0xFF;
				segmentCount--;
				byte[] chunk = input.readNBytes(length);
				packet.write(chunk);

				if (length < 255) {
					return packet.toByteArray();
				}
			}
		}

		private boolean readPage() throws IOException {
			byte[] header = input.readNBytes(27);

			if (header.length < 27 || header[0] != 'O' || header[1] != 'g' || header[2] != 'g' || header[3] != 'S') {
				return false;
			}

			int count = header[26] & 0xFF;
			byte[] lacing = input.readNBytes(count);

			if (lacing.length < count) {
				return false;
			}

			segments = lacing;
			segmentIndex = 0;
			segmentCount = count;
			return true;
		}
	}
}
