package com.nikoltu.w3prep;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The icon pictures of a Windows program (PE file). The program is untrusted input, so every offset and count is
 * checked against the file before it is used; a damaged program gives an IOException, never a runtime error.
 */
final class ExeIcons {
	private static final int RT_ICON = 3;
	private static final int RT_GROUP_ICON = 14;
	private static final int MAX_ENTRIES = 4096;
	private static final int MAX_SIDE = 256;

	/** A picture as ARGB pixels, row by row from the top. */
	static final class Picture {
		final int width;
		final int height;
		final int[] argb;

		Picture(final int width, final int height, final int[] argb) {
			this.width = width;
			this.height = height;
			this.argb = argb;
		}
	}

	private final byte[] file;
	private final int[][] sections;
	private int resources;

	private ExeIcons(final byte[] file) throws IOException {
		this.file = file;
		if ((u16(0) != 0x5A4D)) {
			throw new IOException("not a Windows program");
		}
		final int pe = s32(0x3C);
		if (u32(pe) != 0x00004550L) {
			throw new IOException("not a PE file");
		}
		final int sectionCount = u16(pe + 6);
		final int optionalSize = u16(pe + 20);
		final int optional = pe + 24;
		final int magic = u16(optional);
		final boolean wide = magic == 0x20B;
		if (!wide && (magic != 0x10B)) {
			throw new IOException("unknown optional header");
		}
		final int directoryCount = s32(optional + (wide ? 108 : 92));
		this.sections = new int[sectionCount][];
		final int sectionTable = optional + optionalSize;
		for (int i = 0; i < sectionCount; i++) {
			final int at = sectionTable + (40 * i);
			// virtual size, virtual address, raw size, raw offset
			this.sections[i] = new int[] { s32(at + 8), s32(at + 12), s32(at + 16), s32(at + 20) };
		}
		if (directoryCount <= 2) {
			this.resources = -1;
			return;
		}
		final int resourceRva = s32(optional + (wide ? 112 : 96) + 16);
		this.resources = resourceRva == 0 ? -1 : offsetOf(resourceRva, 16);
	}

	/**
	 * The program's group icons by name ("WAR3.ICO") or, for a numbered one, by "#" and its number ("#101"), each as
	 * the picture {@link #best} chooses; a group without a picture this can read is left out.
	 */
	static Map<String, Picture> read(final byte[] program) throws IOException {
		try {
			return new ExeIcons(program).groups();
		} catch (final IndexOutOfBoundsException | NegativeArraySizeException e) {
			throw new IOException("damaged program", e);
		}
	}

	private Map<String, Picture> groups() throws IOException {
		final Map<String, Picture> pictures = new LinkedHashMap<>();
		if (this.resources < 0) {
			return pictures;
		}
		final Map<String, int[]> icons = new HashMap<>();
		final Map<String, int[]> groups = new LinkedHashMap<>();
		for (final int[] type : entries(this.resources)) {
			if ((type[0] == RT_ICON) || (type[0] == RT_GROUP_ICON)) {
				collect(type, type[0] == RT_ICON ? icons : groups);
			}
		}
		for (final Map.Entry<String, int[]> group : groups.entrySet()) {
			final Picture picture = best(bytes(group.getValue()), icons);
			if (picture != null) {
				pictures.put(group.getKey(), picture);
			}
		}
		return pictures;
	}

	/** Where the resources of one type lie, {offset, size}, by name; each in its first language. */
	private void collect(final int[] type, final Map<String, int[]> into) throws IOException {
		for (final int[] named : entries(subdirectory(type))) {
			final int languages = subdirectory(named);
			if ((u16(languages + 12) + u16(languages + 14)) == 0) {
				continue;
			}
			final int first = s32(languages + 20);
			if (first < 0) {
				continue;
			}
			final int data = this.resources + first;
			final int size = s32(data + 4);
			into.put(nameOf(named[0]), new int[] { offsetOf(s32(data), size), size });
		}
	}

	private byte[] bytes(final int[] place) {
		return java.util.Arrays.copyOfRange(this.file, place[0], place[0] + place[1]);
	}

	/** The group's 48x48 picture of 24 bits if it has one, else its largest and deepest picture this can read. */
	private Picture best(final byte[] group, final Map<String, int[]> icons) {
		if ((group.length < 6) || (le16(group, 2) != 1)) {
			return null;
		}
		final int count = Math.min(le16(group, 4), (group.length - 6) / 14);
		final List<int[]> order = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			final int at = 6 + (14 * i);
			final int side = group[at] == 0 ? 256 : group[at] & 0xFF;
			final int bits = le16(group, at + 6);
			final int rank = (side == 48) && (bits == 24) ? Integer.MAX_VALUE : (side * 64) + bits;
			order.add(new int[] { rank, le16(group, at + 12) });
		}
		order.sort((a, b) -> Integer.compare(b[0], a[0]));
		for (final int[] choice : order) {
			final int[] icon = icons.get("#" + choice[1]);
			if (icon == null) {
				continue;
			}
			try {
				return decode(bytes(icon));
			} catch (final IOException | IndexOutOfBoundsException | NegativeArraySizeException e) {
				// try the next picture
			}
		}
		return null;
	}

	/** An icon picture: a bitmap header, its colours (up to 8 bits), the colour rows and the mask rows, from the bottom. */
	static Picture decode(final byte[] icon) throws IOException {
		final int headerSize = le32(icon, 0);
		final int width = le32(icon, 4);
		final int height = le32(icon, 8) / 2;
		final int bits = le16(icon, 14);
		if ((headerSize < 40) || (headerSize > icon.length) || (width <= 0) || (width > MAX_SIDE) || (height <= 0)
				|| (height > MAX_SIDE) || (le32(icon, 16) != 0)) {
			throw new IOException("unsupported icon picture");
		}
		if ((bits != 1) && (bits != 4) && (bits != 8) && (bits != 24) && (bits != 32)) {
			throw new IOException("unsupported icon depth " + bits);
		}
		int colours = 0;
		if (bits <= 8) {
			colours = le32(icon, 32) == 0 ? 1 << bits : Math.min(le32(icon, 32), 1 << bits);
		}
		final int pixelsAt = headerSize + (4 * colours);
		final int stride = (((width * bits) + 31) / 32) * 4;
		final int maskStride = ((width + 31) / 32) * 4;
		final int maskAt = pixelsAt + (stride * height);
		if (((long) maskAt + ((long) maskStride * height)) > icon.length) {
			throw new IOException("icon picture cut short");
		}
		final int[] argb = new int[width * height];
		boolean anyAlpha = false;
		for (int y = 0; y < height; y++) {
			final int row = pixelsAt + (stride * (height - 1 - y));
			for (int x = 0; x < width; x++) {
				final int colour;
				if (bits == 24) {
					colour = rgb(icon, row + (3 * x));
				} else if (bits == 32) {
					colour = rgb(icon, row + (4 * x)) | ((icon[row + (4 * x) + 3] & 0xFF) << 24);
					anyAlpha |= (colour >>> 24) != 0;
				} else {
					final int bit = x * bits;
					final int index = ((icon[row + (bit / 8)] & 0xFF) >> (8 - bits - (bit % 8))) & ((1 << bits) - 1);
					colour = index < colours ? rgb(icon, headerSize + (4 * index)) : 0;
				}
				argb[(y * width) + x] = colour;
			}
		}
		for (int y = 0; (y < height) && !anyAlpha; y++) {
			final int row = maskAt + (maskStride * (height - 1 - y));
			for (int x = 0; x < width; x++) {
				final int at = (y * width) + x;
				final boolean transparent = ((icon[row + (x / 8)] >> (7 - (x % 8))) & 1) != 0;
				argb[at] = transparent ? 0 : (argb[at] | 0xFF000000);
			}
		}
		return new Picture(width, height, argb);
	}

	private static int rgb(final byte[] bytes, final int at) {
		return (bytes[at] & 0xFF) | ((bytes[at + 1] & 0xFF) << 8) | ((bytes[at + 2] & 0xFF) << 16);
	}

	/** A directory's entries as {name or id, offset}: a subdirectory offset is negative, a data entry's is not. */
	private List<int[]> entries(final int directory) throws IOException {
		final int count = u16(directory + 12) + u16(directory + 14);
		if (count > MAX_ENTRIES) {
			throw new IOException("too many resources");
		}
		final List<int[]> entries = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			final int at = directory + 16 + (8 * i);
			final int target = s32(at + 4);
			entries.add(new int[] { s32(at), target < 0 ? -1 - (target & 0x7FFFFFFF) : target });
		}
		return entries;
	}

	private int subdirectory(final int[] entry) throws IOException {
		if (entry[1] >= 0) {
			throw new IOException("a resource where a directory belongs");
		}
		final int directory = this.resources + (-1 - entry[1]);
		if (directory < 0) {
			throw new IOException("resource directory out of the file");
		}
		return directory;
	}

	private String nameOf(final int id) {
		if (id >= 0) {
			return "#" + id;
		}
		final int at = this.resources + (id & 0x7FFFFFFF);
		final int length = u16(at);
		if ((at + 2 + (2L * length)) > this.file.length) {
			throw new IndexOutOfBoundsException("resource name out of the file");
		}
		return new String(this.file, at + 2, 2 * length, StandardCharsets.UTF_16LE);
	}

	/** The file offset of an address the program's sections hold with this many bytes after it. */
	private int offsetOf(final int rva, final int size) throws IOException {
		for (final int[] section : this.sections) {
			final long start = section[1] & 0xFFFFFFFFL;
			final long raw = section[2] & 0xFFFFFFFFL;
			final long at = (rva & 0xFFFFFFFFL) - start;
			if ((at >= 0) && (size >= 0) && ((at + size) <= raw)) {
				final long offset = (section[3] & 0xFFFFFFFFL) + at;
				if ((offset + size) <= this.file.length) {
					return (int) offset;
				}
			}
		}
		throw new IOException("address outside the program's sections");
	}

	private int u16(final int at) {
		return le16(this.file, at);
	}

	private int s32(final int at) {
		return le32(this.file, at);
	}

	private long u32(final int at) {
		return le32(this.file, at) & 0xFFFFFFFFL;
	}

	private static int le16(final byte[] bytes, final int at) {
		return (bytes[at] & 0xFF) | ((bytes[at + 1] & 0xFF) << 8);
	}

	private static int le32(final byte[] bytes, final int at) {
		return (bytes[at] & 0xFF) | ((bytes[at + 1] & 0xFF) << 8) | ((bytes[at + 2] & 0xFF) << 16)
				| ((bytes[at + 3] & 0xFF) << 24);
	}
}
