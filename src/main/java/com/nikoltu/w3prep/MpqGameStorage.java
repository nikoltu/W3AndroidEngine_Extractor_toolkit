package com.nikoltu.w3prep;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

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
	private final String locale;
	private final Map<String, Path> looseMaps = new HashMap<>();

	private MpqGameStorage(final OldInstall install, final String version) {
		this.install = install;
		this.version = version;
		this.locale = install.language();
	}

	public static MpqGameStorage open(final Path folder) throws PackException {
		final OldInstall install = OldInstall.open(folder);
		return new MpqGameStorage(install, readVersion(folder));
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
	public List<StorageEntry> listEntries() throws IOException {
		final List<StorageEntry> entries = new ArrayList<>();
		for (final OldInstall.OldFile file : this.install.listFiles().values()) {
			entries.add(new StorageEntry(PackPlanner.ROOT + "\\" + file.getName(), file.getSize(), true));
		}
		this.looseMaps.clear();
		final Path maps = child(this.install.getFolder(), "maps");
		if (maps != null) {
			try (Stream<Path> files = Files.walk(maps)) {
				for (final Path file : (Iterable<Path>) files::iterator) {
					final String relative = maps.relativize(file).toString().replace('/', '\\');
					if (Files.isRegularFile(file) && isShippedMap(relative)) {
						final String path = PackPlanner.ROOT + "\\maps\\" + relative;
						this.looseMaps.put(path, file);
						entries.add(new StorageEntry(path, Files.size(file), true));
					}
				}
			}
		}
		return entries;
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
		final Path map = this.looseMaps.get(path);
		if (map != null) {
			return Files.readAllBytes(map);
		}
		if (!path.startsWith(PackPlanner.ROOT + "\\")) {
			throw new IOException("not in the file list");
		}
		return this.install.read(path.substring(PackPlanner.ROOT.length() + 1));
	}

	/** The version of the first version file found, as "1.29.2.9231", or "unknown". */
	static String readVersion(final Path folder) {
		for (final String name : VERSION_FILES) {
			final Path file = child(folder, name);
			if (file == null) {
				continue;
			}
			try {
				final String version = fileVersion(Files.readAllBytes(file));
				if (version != null) {
					return version;
				}
			} catch (final IOException e) {
				// try the next file
			}
		}
		return "unknown";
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

	/** The child of this name in any letter case, or null. */
	private static Path child(final Path folder, final String lowerCaseName) {
		try (DirectoryStream<Path> children = Files.newDirectoryStream(folder)) {
			for (final Path child : children) {
				if (lowerCaseName.equals(child.getFileName().toString().toLowerCase(Locale.ROOT))) {
					return child;
				}
			}
		} catch (final IOException e) {
			return null;
		}
		return null;
	}

	@Override
	public void close() {
		this.install.close();
	}
}
