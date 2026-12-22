package com.nikoltu.w3prep;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The main menu's edition pictures (the orc of Reign of Chaos, Arthas of The Frozen Throne) for a game before 1.28,
 * whose archives do not have them: the game's programs carry the same pictures as their icons. They are written as
 * the files 1.28 added, so the launcher finds them where it looks in newer games.
 */
final class EditionIcons {
	static final String FOLDER = "UI\\Widgets\\Glues\\";
	private static final String[] EDITIONS = { "ROC", "TFT" };
	private static final String[] STATES = { "Up", "Down", "Disabled" };
	/** war3.exe names both icons; the two launchers have one each. */
	private static final String GAME = "war3.exe";
	private static final String[] GROUPS = { "WAR3.ICO", "WAR3X.ICO" };
	private static final String[] LAUNCHERS = { "Warcraft III.exe", "Frozen Throne.exe" };
	private static final long MAX_PROGRAM = 64L << 20;

	private EditionIcons() {
	}

	/** The file of an edition (0 Reign of Chaos, 1 The Frozen Throne) in a state (0 up, 1 down, 2 disabled). */
	static String name(final int edition, final int state) {
		return FOLDER + "GlueScreen-" + EDITIONS[edition] + "-EditionButton-" + STATES[state] + ".blp";
	}

	/**
	 * The edition files the install's archives lack, by name, as BLP files; only for the editions it has. Empty when
	 * the archives have them or no program of the game has the icons: the launcher then shows its own button.
	 */
	static Map<String, byte[]> missing(final OldInstall install) {
		return missing(install.getAccess(), install::has, install.hasFrozenThrone());
	}

	static Map<String, byte[]> missing(final FolderAccess folder, final Predicate<String> archived,
			final boolean frozenThrone) {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		final int editions = frozenThrone ? 2 : 1;
		Map<String, ExeIcons.Picture> game = null;
		for (int edition = 0; edition < editions; edition++) {
			if (archived.test(name(edition, 0))) {
				continue;
			}
			if (game == null) {
				game = icons(folder, GAME);
			}
			ExeIcons.Picture picture = game.get(GROUPS[edition]);
			if (picture == null) {
				picture = first(icons(folder, LAUNCHERS[edition]));
			}
			if (picture == null) {
				continue;
			}
			files.put(name(edition, 0), blp(picture.width, picture.height, picture.argb));
			files.put(name(edition, 1), blp(picture.width, picture.height, pressed(picture.argb)));
			files.put(name(edition, 2), blp(picture.width, picture.height, disabled(picture.argb)));
		}
		return files;
	}

	/** The icons of a program of the install by group, or none when it is missing or cannot be read. */
	static Map<String, ExeIcons.Picture> icons(final FolderAccess folder, final String program) {
		try {
			final FolderAccess.Child child = folder.child(program);
			if ((child == null) || child.isFolder() || (child.getSize() > MAX_PROGRAM)) {
				return new LinkedHashMap<>();
			}
			return ExeIcons.read(MpqGameStorage.readAll(folder, child.getName()));
		} catch (final IOException e) {
			return new LinkedHashMap<>();
		}
	}

	/** A launcher's own icon: its numbered group with the lowest number, the one Windows shows for the program. */
	private static ExeIcons.Picture first(final Map<String, ExeIcons.Picture> icons) {
		ExeIcons.Picture found = null;
		long lowest = Long.MAX_VALUE;
		for (final Map.Entry<String, ExeIcons.Picture> icon : icons.entrySet()) {
			if (!icon.getKey().startsWith("#")) {
				continue;
			}
			final long number = Long.parseLong(icon.getKey().substring(1));
			if (number < lowest) {
				lowest = number;
				found = icon.getValue();
			}
		}
		return found;
	}

	static int[] pressed(final int[] argb) {
		final int[] out = new int[argb.length];
		for (int i = 0; i < argb.length; i++) {
			final int c = argb[i];
			out[i] = (c & 0xFF000000) | (scale(c >> 16, 6) << 16) | (scale(c >> 8, 6) << 8) | scale(c, 6);
		}
		return out;
	}

	static int[] disabled(final int[] argb) {
		final int[] out = new int[argb.length];
		for (int i = 0; i < argb.length; i++) {
			final int c = argb[i];
			final int grey = scale(((((c >> 16) & 0xFF) * 30) + (((c >> 8) & 0xFF) * 59) + ((c & 0xFF) * 11)) / 100,
					5);
			out[i] = (c & 0xFF000000) | (grey << 16) | (grey << 8) | grey;
		}
		return out;
	}

	/** A colour channel at tenths of its brightness. */
	private static int scale(final int channel, final int tenths) {
		return ((channel & 0xFF) * tenths) / 10;
	}

	/**
	 * A BLP2 of plain BGRA pixels with 8 bits of alpha and no smaller levels: the pictures keep every colour, and the
	 * launcher shows them at one size. The palette area stays, empty, as BLP2 files have it.
	 */
	static byte[] blp(final int width, final int height, final int[] argb) {
		final int header = 148 + 1024;
		final byte[] out = new byte[header + (4 * width * height)];
		out[0] = 'B';
		out[1] = 'L';
		out[2] = 'P';
		out[3] = '2';
		put32(out, 4, 1);
		out[8] = 3;
		out[9] = 8;
		out[10] = 8;
		out[11] = 0;
		put32(out, 12, width);
		put32(out, 16, height);
		put32(out, 20, header);
		put32(out, 84, 4 * width * height);
		for (int i = 0; i < argb.length; i++) {
			final int c = argb[i];
			final int at = header + (4 * i);
			out[at] = (byte) c;
			out[at + 1] = (byte) (c >> 8);
			out[at + 2] = (byte) (c >> 16);
			out[at + 3] = (byte) (c >>> 24);
		}
		return out;
	}

	private static void put32(final byte[] bytes, final int at, final int value) {
		bytes[at] = (byte) value;
		bytes[at + 1] = (byte) (value >> 8);
		bytes[at + 2] = (byte) (value >> 16);
		bytes[at + 3] = (byte) (value >> 24);
	}
}
