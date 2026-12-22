package com.nikoltu.w3prep;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Made-up programs only: the icons are flat colours, not the game's pictures. */
class EditionIconsTest {
	private static final int RED = 0xC02010;
	private static final int BLUE = 0x1030C0;
	private static final int GREEN = 0x10A020;

	@TempDir
	Path temp;

	@Test
	void theGroupsAreKnownByNameAndTheLargeTrueColourPictureIsTaken() throws Exception {
		final Program program = new Program();
		program.icon(1, icon(16, 4, RED));
		program.icon(2, icon(48, 24, RED));
		program.icon(3, icon(32, 32, BLUE));
		program.icon(4, icon(48, 24, BLUE));
		// the Frozen Throne's group first: the names, not the order, tell them apart
		program.group("WAR3X.ICO", 3, 4);
		program.group("WAR3.ICO", 1, 2);
		program.group(7, 1);
		final Map<String, ExeIcons.Picture> icons = ExeIcons.read(program.bytes());
		assertEquals(Arrays.asList("WAR3X.ICO", "WAR3.ICO", "#7"), new ArrayList<>(icons.keySet()));
		final ExeIcons.Picture roc = icons.get("WAR3.ICO");
		assertEquals(48, roc.width);
		assertEquals(48, roc.height);
		assertEquals(0, roc.argb[0] >>> 24, "the mask leaves the top left corner out");
		assertEquals(0xFF000000 | RED, roc.argb[(10 * 48) + 20]);
		assertEquals(0xFF000000 | BLUE, icons.get("WAR3X.ICO").argb[(47 * 48) + 47]);
		assertEquals(16, icons.get("#7").width);
	}

	@Test
	void bothEditionsComeFromTheGameInAllThreeStates() throws Exception {
		Files.write(this.temp.resolve("War3.exe"), game().bytes());
		final Map<String, byte[]> files = EditionIcons.missing(FolderAccess.of(this.temp), name -> false, true);
		assertEquals(Arrays.asList("UI\\Widgets\\Glues\\GlueScreen-ROC-EditionButton-Up.blp",
				"UI\\Widgets\\Glues\\GlueScreen-ROC-EditionButton-Down.blp",
				"UI\\Widgets\\Glues\\GlueScreen-ROC-EditionButton-Disabled.blp",
				"UI\\Widgets\\Glues\\GlueScreen-TFT-EditionButton-Up.blp",
				"UI\\Widgets\\Glues\\GlueScreen-TFT-EditionButton-Down.blp",
				"UI\\Widgets\\Glues\\GlueScreen-TFT-EditionButton-Disabled.blp"), new ArrayList<>(files.keySet()));
		final int[] up = readBlp(files.get(EditionIcons.name(0, 0)));
		assertEquals(48 * 48, up.length);
		assertEquals(0, up[0] >>> 24);
		final int pixel = (10 * 48) + 20;
		assertEquals(0xFF000000 | RED, up[pixel]);
		assertEquals(0xFF000000 | BLUE, readBlp(files.get(EditionIcons.name(1, 0)))[pixel]);
		final int down = readBlp(files.get(EditionIcons.name(0, 1)))[pixel];
		assertTrue(((down >> 16) & 0xFF) < ((RED >> 16) & 0xFF), "pressed is darker");
		final int disabled = readBlp(files.get(EditionIcons.name(0, 2)))[pixel];
		assertEquals(disabled & 0xFF, (disabled >> 8) & 0xFF, "disabled is grey");
		assertEquals(disabled & 0xFF, (disabled >> 16) & 0xFF, "disabled is grey");
	}

	@Test
	void onlyWhatTheArchivesLackIsMade() throws Exception {
		Files.write(this.temp.resolve("war3.exe"), game().bytes());
		final FolderAccess folder = FolderAccess.of(this.temp);
		assertEquals(3, EditionIcons.missing(folder, name -> false, false).size(), "Reign of Chaos only");
		assertTrue(EditionIcons.missing(folder, name -> name.contains("EditionButton-Up"), true).isEmpty(),
				"a game from 1.28 has its own");
		assertTrue(EditionIcons.missing(folder, name -> name.contains("ROC"), true).keySet().stream()
				.allMatch(name -> name.contains("TFT")));
	}

	@Test
	void theLaunchersGiveTheIconsWhenTheGameHasNone() throws Exception {
		final Program reign = new Program();
		reign.icon(1, icon(48, 24, RED));
		reign.icon(2, icon(48, 24, GREEN));
		reign.group(200, 2);
		reign.group(101, 1);
		Files.write(this.temp.resolve("Warcraft III.exe"), reign.bytes());
		final Program frozen = new Program();
		frozen.icon(1, icon(48, 24, BLUE));
		frozen.group(101, 1);
		Files.write(this.temp.resolve("Frozen Throne.exe"), frozen.bytes());
		final Map<String, byte[]> files = EditionIcons.missing(FolderAccess.of(this.temp), name -> false, true);
		assertEquals(6, files.size());
		assertEquals(0xFF000000 | RED, readBlp(files.get(EditionIcons.name(0, 0)))[500]);
		assertEquals(0xFF000000 | BLUE, readBlp(files.get(EditionIcons.name(1, 0)))[500]);
	}

	@Test
	void aMissingOrDamagedProgramGivesNoIconsAndNoError() throws Exception {
		assertTrue(EditionIcons.missing(FolderAccess.of(this.temp), name -> false, true).isEmpty());
		final byte[] whole = game().bytes();
		Files.write(this.temp.resolve("war3.exe"), Arrays.copyOf(whole, whole.length / 2));
		Files.write(this.temp.resolve("Warcraft III.exe"), "not a program".getBytes(StandardCharsets.US_ASCII));
		assertTrue(EditionIcons.missing(FolderAccess.of(this.temp), name -> false, true).isEmpty());
	}

	@Test
	void aDamagedProgramOnlyEverGivesAnIOException() throws Exception {
		final byte[] whole = game().bytes();
		final Random random = new Random(1);
		for (int round = 0; round < 3000; round++) {
			final byte[] broken = Arrays.copyOf(whole, round % 7 == 0 ? random.nextInt(whole.length) : whole.length);
			for (int change = 0; change < 1 + random.nextInt(8); change++) {
				if (broken.length > 0) {
					broken[random.nextInt(broken.length)] = (byte) random.nextInt();
				}
			}
			try {
				ExeIcons.read(broken);
			} catch (final IOException e) {
				// expected for most
			}
		}
	}

	private static Program game() {
		final Program program = new Program();
		program.icon(1, icon(48, 24, RED));
		program.icon(2, icon(48, 24, BLUE));
		program.group("BLIZZARDICON.ICO", 1);
		program.group("WAR3X.ICO", 2);
		program.group("WAR3.ICO", 1);
		return program;
	}

	/** An icon picture of one colour whose mask hides the top left pixel. */
	private static byte[] icon(final int side, final int bits, final int rgb) {
		final ByteBuffer out = le(40 + (bits <= 8 ? 4 << bits : 0) + (stride(side, bits) * side)
				+ (stride(side, 1) * side));
		out.putInt(40).putInt(side).putInt(side * 2).putShort((short) 1).putShort((short) bits).putInt(0);
		out.position(40);
		if (bits <= 8) {
			out.putInt(0);
			out.putInt(rgb);
			out.position(40 + (4 << bits));
		}
		for (int y = 0; y < side; y++) {
			final int row = out.position();
			for (int x = 0; x < side; x++) {
				if (bits == 24) {
					out.put((byte) rgb).put((byte) (rgb >> 8)).put((byte) (rgb >> 16));
				} else if (bits == 32) {
					out.putInt(0xFF000000 | rgb);
				} else if (bits == 4) {
					out.put(row + (x / 2), (byte) 0x11);
				}
			}
			out.position(row + stride(side, bits));
		}
		final int mask = out.position();
		// rows run from the bottom: the top row is the last
		out.put(mask + (stride(side, 1) * (side - 1)), (byte) 0x80);
		return out.array();
	}

	private static int stride(final int side, final int bits) {
		return (((side * bits) + 31) / 32) * 4;
	}

	private static ByteBuffer le(final int size) {
		return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
	}

	/** The pixels of a BLP2 of plain BGRA content, read as the engine's decoder reads them. */
	private static int[] readBlp(final byte[] file) {
		final ByteBuffer data = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
		assertEquals("BLP2", new String(file, 0, 4, StandardCharsets.US_ASCII));
		assertEquals(1, data.getInt(4));
		assertEquals(3, data.get(8));
		assertEquals(8, data.get(9));
		assertEquals(0, data.get(11));
		final int width = data.getInt(12);
		final int height = data.getInt(16);
		final int offset = data.getInt(20);
		assertEquals(4 * width * height, data.getInt(84));
		assertEquals(file.length, offset + (4 * width * height));
		final int[] argb = new int[width * height];
		for (int i = 0; i < argb.length; i++) {
			final int at = offset + (4 * i);
			argb[i] = (file[at] & 0xFF) | ((file[at + 1] & 0xFF) << 8) | ((file[at + 2] & 0xFF) << 16)
					| ((file[at + 3] & 0xFF) << 24);
		}
		return argb;
	}

	/** A PE32 program with one resource section of icons and icon groups. */
	private static final class Program {
		private final Map<Object, byte[]> icons = new LinkedHashMap<>();
		private final Map<Object, byte[]> groups = new LinkedHashMap<>();

		void icon(final int id, final byte[] picture) {
			this.icons.put(id, picture);
		}

		void group(final Object name, final int... ids) {
			final ByteBuffer group = le(6 + (14 * ids.length));
			group.putShort((short) 0).putShort((short) 1).putShort((short) ids.length);
			for (final int id : ids) {
				final byte[] icon = this.icons.get(id);
				final ByteBuffer header = ByteBuffer.wrap(icon).order(ByteOrder.LITTLE_ENDIAN);
				final int side = header.getInt(4);
				group.put((byte) side).put((byte) side).put((byte) 0).put((byte) 0).putShort((short) 1)
						.putShort(header.getShort(14)).putInt(icon.length).putShort((short) id);
			}
			this.groups.put(name, group.array());
		}

		byte[] bytes() {
			final byte[] resources = resources(0x1000);
			final int raw = 0x200;
			final ByteBuffer out = le(raw + resources.length);
			out.putShort(0, (short) 0x5A4D).putInt(0x3C, 0x40);
			out.putInt(0x40, 0x4550).putShort(0x44, (short) 0x14C).putShort(0x46, (short) 1)
					.putShort(0x54, (short) 224);
			final int optional = 0x58;
			out.putShort(optional, (short) 0x10B).putInt(optional + 92, 16);
			out.putInt(optional + 96 + 16, 0x1000).putInt(optional + 96 + 20, resources.length);
			final int section = optional + 224;
			out.position(section);
			out.put(".rsrc\0\0\0".getBytes(StandardCharsets.US_ASCII));
			out.putInt(resources.length).putInt(0x1000).putInt(resources.length).putInt(raw);
			out.position(raw);
			out.put(resources);
			return out.array();
		}

		/** The resource tree: types, then names, then one language each, then the data entries and the data. */
		private byte[] resources(final int rva) {
			final List<Map<Object, byte[]>> types = Arrays.asList(this.icons, this.groups);
			final int[] typeIds = { 3, 14 };
			int at = 16 + (8 * types.size());
			final int[] typeDirectory = new int[types.size()];
			for (int t = 0; t < types.size(); t++) {
				typeDirectory[t] = at;
				at += 16 + (8 * types.get(t).size());
			}
			final List<Object[]> all = new ArrayList<>();
			for (int t = 0; t < types.size(); t++) {
				for (final Map.Entry<Object, byte[]> entry : types.get(t).entrySet()) {
					all.add(new Object[] { t, entry.getKey(), entry.getValue() });
				}
			}
			final int languages = at;
			at += 24 * all.size();
			final int dataEntries = at;
			at += 16 * all.size();
			final ByteArrayOutputStream tail = new ByteArrayOutputStream();
			final int tailStart = at;
			final int[] nameAt = new int[all.size()];
			final int[] dataAt = new int[all.size()];
			for (int i = 0; i < all.size(); i++) {
				if (all.get(i)[1] instanceof String) {
					final String name = (String) all.get(i)[1];
					nameAt[i] = tailStart + tail.size();
					final ByteBuffer text = le(2 + (2 * name.length()));
					text.putShort((short) name.length()).put(name.getBytes(StandardCharsets.UTF_16LE));
					tail.write(text.array(), 0, text.capacity());
				}
			}
			for (int i = 0; i < all.size(); i++) {
				while ((tail.size() % 4) != 0) {
					tail.write(0);
				}
				dataAt[i] = tailStart + tail.size();
				final byte[] data = (byte[]) all.get(i)[2];
				tail.write(data, 0, data.length);
			}
			final ByteBuffer out = le(tailStart + tail.size());
			out.putShort(14, (short) types.size());
			for (int t = 0; t < types.size(); t++) {
				out.putInt(16 + (8 * t), typeIds[t]).putInt(20 + (8 * t), 0x80000000 | typeDirectory[t]);
			}
			final int[] filled = new int[types.size()];
			for (int i = 0; i < all.size(); i++) {
				final int t = (Integer) all.get(i)[0];
				final boolean named = all.get(i)[1] instanceof String;
				final int directory = typeDirectory[t];
				out.putShort(directory + (named ? 12 : 14), (short) (out.getShort(directory + (named ? 12 : 14)) + 1));
				final int entry = directory + 16 + (8 * filled[t]++);
				out.putInt(entry, named ? 0x80000000 | nameAt[i] : (Integer) all.get(i)[1]);
				final int language = languages + (24 * i);
				out.putInt(entry + 4, 0x80000000 | language);
				out.putShort(language + 14, (short) 1).putInt(language + 16, 1033).putInt(language + 20,
						dataEntries + (16 * i));
				out.putInt(dataEntries + (16 * i), rva + dataAt[i]).putInt(dataEntries + (16 * i) + 4,
						((byte[]) all.get(i)[2]).length);
			}
			out.position(tailStart);
			out.put(tail.toByteArray());
			return out.array();
		}
	}

	@Test
	void theBlpHoldsTheExactPixels() {
		final int[] argb = { 0x00000000, 0xFF102030, 0x80FFFFFF, 0xFF000000 };
		assertArrayEquals(argb, readBlp(EditionIcons.blp(2, 2, argb)));
	}
}
