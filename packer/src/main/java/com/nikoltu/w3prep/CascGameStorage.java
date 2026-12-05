package com.nikoltu.w3prep;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.nikoltu.w3packer.hiveworkshop.blizzard.casc.info.Info;
import com.nikoltu.w3packer.hiveworkshop.blizzard.casc.io.WarcraftIIICASC;
import com.nikoltu.w3packer.hiveworkshop.blizzard.casc.nio.HashMismatchException;
import com.nikoltu.w3packer.hiveworkshop.blizzard.casc.vfs.VirtualFileSystem.PathResult;

public final class CascGameStorage implements GameStorage {
	private static final Pattern OLD_LOCAL = Pattern.compile("([a-z]{4})-war3local\\.mpq");
	private final WarcraftIIICASC casc;
	private final String version;
	private final Map<String, PathResult> results = new HashMap<>();
	private List<StorageEntry> listed;
	private boolean verifyBlocks = true;
	private final List<String> unreadableNames = new ArrayList<>();

	public CascGameStorage(final Path installFolder) throws IOException {
		this.casc = new WarcraftIIICASC(installFolder, false);
		this.version = readVersion(this.casc.getBuildInfo(), this.casc.getActiveRecordIndex());
	}

	private static String readVersion(final Info info, final int record) {
		final int field = info.getFieldIndex("Version");
		if (field == -1) {
			return "unknown";
		}
		final String value = info.getField(record, field);
		return (value == null) || value.isEmpty() ? "unknown" : value;
	}

	/** A field of the install's active build record (".build.info"), or null. */
	String buildInfoField(final String name) {
		return SourceCheck.activeField(this.casc.getBuildInfo(), name);
	}

	@Override
	public String getVersion() {
		return this.version;
	}

	@Override
	public synchronized List<StorageEntry> listEntries() throws IOException {
		// Enumerating the root index is the slow part of describe and check, which ask for it several times on one
		// opened install; the install does not change while it is open.
		if (this.listed != null) {
			return this.listed;
		}
		final List<PathResult> all = this.casc.getRootFileSystem().enumerateEntries();
		final List<StorageEntry> entries = new ArrayList<>(all.size());
		this.results.clear();
		this.unreadableNames.clear();
		for (final PathResult result : all) {
			if (!result.isFile() || result.isTVFS()) {
				continue;
			}
			final String path;
			try {
				path = result.getPath();
			} catch (final CharacterCodingException e) {
				this.unreadableNames.add(lenientPath(result.getPathFragments()));
				continue;
			}
			final String shown = currentLayout(path);
			this.results.put(shown, result);
			entries.add(new StorageEntry(shown, result.getFileSize(), result.existsInStorage()));
		}
		this.listed = Collections.unmodifiableList(entries);
		return this.listed;
	}

	@Override
	public byte[] read(final String path) throws IOException {
		final PathResult result = this.results.get(path);
		if (result == null) {
			throw new IOException("not in the file list");
		}
		if (!result.existsInStorage()) {
			throw new IOException("data missing from storage");
		}
		final ByteBuffer buffer = result.readFile(null, this.verifyBlocks);
		buffer.flip();
		if (buffer.hasArray() && (buffer.arrayOffset() == 0) && (buffer.remaining() == buffer.array().length)) {
			return buffer.array();
		}
		final byte[] data = new byte[buffer.remaining()];
		buffer.get(data);
		return data;
	}

	/**
	 * 1.30 keeps the old archives as folders ("war3.mpq\", "deprecated.mpq\", "enus-war3local.mpq\"). They are shown
	 * where 1.31 and newer keep the same files, so one Classic plan serves every CASC game.
	 */
	static String currentLayout(final String path) {
		final int slash = path.indexOf('\\');
		if (slash == -1) {
			return path;
		}
		final String folder = path.substring(0, slash).toLowerCase(Locale.ROOT);
		final String rest = path.substring(slash);
		if (folder.equals("war3.mpq")) {
			return "war3.w3mod" + rest;
		}
		if (folder.equals("deprecated.mpq")) {
			return "war3.w3mod\\_deprecated.w3mod" + rest;
		}
		final Matcher local = OLD_LOCAL.matcher(folder);
		if (local.matches()) {
			return "war3.w3mod\\_locales\\" + local.group(1) + ".w3mod" + rest;
		}
		return path;
	}

	static String lenientPath(final byte[][] fragments) {
		final List<String> parts = new ArrayList<>(fragments.length);
		for (final byte[] fragment : fragments) {
			parts.add(new String(fragment, StandardCharsets.UTF_8));
		}
		return String.join("\\", parts);
	}

	@Override
	public List<String> getUnreadableNames() {
		return Collections.unmodifiableList(this.unreadableNames);
	}

	@Override
	public BlockCheck calibrate(final List<String> samplePaths) {
		int matched = 0;
		int mismatched = 0;
		int unreadable = 0;
		for (final String path : samplePaths) {
			final PathResult result = this.results.get(path);
			if ((result == null) || !result.existsInStorage()) {
				continue;
			}
			try {
				result.readFile(null, true);
				matched++;
			} catch (final HashMismatchException e) {
				try {
					result.readFile(null, false);
					mismatched++;
				} catch (final IOException | RuntimeException again) {
					unreadable++;
				}
			} catch (final IOException | RuntimeException e) {
				unreadable++;
			}
		}
		final BlockCheck check = new BlockCheck(matched, mismatched, unreadable);
		this.verifyBlocks = check.isEnabled();
		return check;
	}

	@Override
	public void close() throws IOException {
		this.casc.close();
	}
}
