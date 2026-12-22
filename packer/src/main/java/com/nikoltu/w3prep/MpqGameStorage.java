package com.nikoltu.w3prep;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * An old install (before 1.30) read as if it were the current game's storage: the files of its MPQ archives, merged
 * in the game's order, lie under "war3.w3mod" as the Classic files of the current game do, so the same Classic package
 * comes out. The Blizzard maps of the install's Maps folder are added; downloaded and own maps are not.
 */
public final class MpqGameStorage implements GameStorage {
	/** The Maps folders the game ships, below the install's Maps folder; the maps directly in it ship too. */
	private static final List<String> SHIPPED_MAP_FOLDERS = Arrays.asList("frozenthrone", "scenario", "campaign");
	private static final List<String> MAP_EXTENSIONS = Arrays.asList(".w3m", ".w3x");
	/** Where an old install keeps its version: game.dll up to 1.27, the game itself from 1.28. */
	private static final List<String> VERSION_FILES = Arrays.asList("game.dll", "warcraft iii.exe", "war3.exe",
			"frozen throne.exe");

	private final OldInstall install;
	private final String version;
	private List<StorageEntry> listed;
	private final String locale;
	/** A loose map's storage path to its folder and file name. */
	private final Map<String, LooseFile> looseMaps = new HashMap<>();
	/** Files the archives lack that come from the game's programs, by storage path. */
	private final Map<String, byte[]> madeFiles = new HashMap<>();

	private MpqGameStorage(final OldInstall install, final String version) {
		this.install = install;
		this.version = version;
		this.locale = install.language();
	}

	public static MpqGameStorage open(final Path folder) throws PackException {
		return open(FolderAccess.of(folder));
	}

	public static MpqGameStorage open(final FolderAccess folder) throws PackException {
		final OldInstall install = OldInstall.open(folder);
		return new MpqGameStorage(install, readVersion(folder));
	}

	OldInstall getInstall() {
		return this.install;
	}

	@Override
	public String getVersion() {
		return this.version;
	}

	@Override
	public String getLocale() {
		return this.locale;
	}

	@Override
	public String getSource() {
		return "mpq";
	}

	@Override
	public synchronized List<StorageEntry> listEntries() throws IOException {
		// Reading every archive's (listfile) and sizing each name takes seconds on a phone, and describe and check ask
		// several times; the install does not change while it is open.
		if (this.listed != null) {
			return this.listed;
		}
		final List<StorageEntry> entries = new ArrayList<>();
		for (final OldInstall.OldFile file : this.install.listFiles().values()) {
			entries.add(new StorageEntry(PackPlanner.ROOT + "\\" + file.getName(), file.getSize(), true));
		}
		this.madeFiles.clear();
		for (final Map.Entry<String, byte[]> made : EditionIcons.missing(this.install).entrySet()) {
			final String path = PackPlanner.ROOT + "\\" + made.getKey();
			this.madeFiles.put(path, made.getValue());
			entries.add(new StorageEntry(path, made.getValue().length, true));
		}
		this.looseMaps.clear();
		final FolderAccess.Child maps = this.install.getAccess().child("maps");
		if ((maps != null) && maps.isFolder()) {
			addMaps(this.install.getAccess().folder(maps.getName()), "", entries);
		}
		this.listed = Collections.unmodifiableList(entries);
		return this.listed;
	}

	private void addMaps(final FolderAccess folder, final String relativeFolder, final List<StorageEntry> entries)
			throws IOException {
		for (final FolderAccess.Child child : folder.children()) {
			final String relative = relativeFolder + child.getName();
			if (child.isFolder()) {
				addMaps(folder.folder(child.getName()), relative + "\\", entries);
			} else if (isShippedMap(relative)) {
				final String path = PackPlanner.ROOT + "\\maps\\" + relative;
				this.looseMaps.put(path, new LooseFile(folder, child.getName()));
				entries.add(new StorageEntry(path, child.getSize(), true));
			}
		}
	}

	private static final class LooseFile {
		final FolderAccess folder;
		final String name;

		LooseFile(final FolderAccess folder, final String name) {
			this.folder = folder;
			this.name = name;
		}
	}

	static boolean isShippedMap(final String relative) {
		final String name = relative.toLowerCase(Locale.ROOT);
		if (MAP_EXTENSIONS.stream().noneMatch(name::endsWith)) {
			return false;
		}
		final int slash = name.indexOf('\\');
		return (slash == -1) || SHIPPED_MAP_FOLDERS.contains(name.substring(0, slash));
	}

	@Override
	public byte[] read(final String path) throws IOException {
		final LooseFile map = this.looseMaps.get(path);
		if (map != null) {
			return readAll(map.folder, map.name);
		}
		final byte[] made = this.madeFiles.get(path);
		if (made != null) {
			return made.clone();
		}
		if (!path.startsWith(PackPlanner.ROOT + "\\")) {
			throw new IOException("not in the file list");
		}
		return this.install.read(path.substring(PackPlanner.ROOT.length() + 1));
	}

	/**
	 * The version of the first version file found, as "1.29.2.9231"; for a Mac install, whose programs are not Windows
	 * ones, the version its application bundle names; else "unknown".
	 */
	static String readVersion(final Path folder) {
		return readVersion(FolderAccess.of(folder));
	}

	static String readVersion(final FolderAccess folder) {
		for (final String name : VERSION_FILES) {
			try {
				final FolderAccess.Child file = folder.child(name);
				if ((file == null) || file.isFolder()) {
					continue;
				}
				final String version = fileVersion(readAll(folder, file.getName()));
				if (version != null) {
					return version;
				}
			} catch (final IOException e) {
				// try the next file
			}
		}
		final String macVersion = macVersion(folder);
		return macVersion != null ? macVersion : "unknown";
	}

	private static String macVersion(final FolderAccess folder) {
		try {
			for (final FolderAccess.Child child : folder.children()) {
				if (!child.isFolder() || !child.getName().toLowerCase(Locale.ROOT).endsWith(".app")) {
					continue;
				}
				final FolderAccess contents = folder.folder(child.getName()).folder("Contents");
				final String version = plistVersion(
						new String(readAll(contents, "Info.plist"), java.nio.charset.StandardCharsets.UTF_8));
				if (version != null) {
					return version;
				}
			}
		} catch (final IOException | RuntimeException e) {
			// no bundle that names a version
		}
		return null;
	}

	/** The bundle's version from an XML Info.plist, preferring the full CFBundleVersion ("1.27.0.52240"). */
	static String plistVersion(final String plist) {
		for (final String key : Arrays.asList("CFBundleVersion", "CFBundleShortVersionString")) {
			final java.util.regex.Matcher matcher = java.util.regex.Pattern
					.compile("<key>" + key + "</key>\\s*<string>\\s*(1\\.\\d+(?:\\.\\d+)*)\\s*</string>")
					.matcher(plist);
			if (matcher.find()) {
				return matcher.group(1);
			}
		}
		return null;
	}

	static byte[] readAll(final FolderAccess folder, final String name) throws IOException {
		try (java.nio.channels.SeekableByteChannel channel = folder.open(name)) {
			final long size = channel.size();
			if (size > Integer.MAX_VALUE) {
				throw new IOException(name + " is too large");
			}
			final java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocate((int) size);
			while (buffer.hasRemaining()) {
				if (channel.read(buffer) < 0) {
					throw new IOException(name + " ended early");
				}
			}
			return buffer.array();
		}
	}

	/** The file version of a Windows program's fixed version block, which starts with the signature FEEF04BD. */
	static String fileVersion(final byte[] program) {
		for (int i = 0; (i + 16) <= program.length; i++) {
			if ((program[i] == (byte) 0xBD) && (program[i + 1] == 0x04) && (program[i + 2] == (byte) 0xEF)
					&& (program[i + 3] == (byte) 0xFE)) {
				final long high = uint(program, i + 8);
				final long low = uint(program, i + 12);
				return (high >>> 16) + "." + (high & 0xFFFF) + "." + (low >>> 16) + "." + (low & 0xFFFF);
			}
		}
		return null;
	}

	private static long uint(final byte[] bytes, final int at) {
		return (bytes[at] & 0xFFL) | ((bytes[at + 1] & 0xFFL) << 8) | ((bytes[at + 2] & 0xFFL) << 16)
				| ((bytes[at + 3] & 0xFFL) << 24);
	}

	@Override
	public void close() {
		this.install.close();
	}
}
