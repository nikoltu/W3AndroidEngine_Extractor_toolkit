package com.nikoltu.w3prep;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.CRC32;

/**
 * The Reforged/DE choice: a copy of the game's CASC storage, which the Android launcher reads in place. Only what the
 * storage needs is copied (.build.info and Data\config, Data\data, Data\indices), not the game's programs.
 */
public final class StorageCopy {
	public static final String FOLDER_NAME = "Warcraft III";
	/** Marks a folder this tool wrote, so a later run may replace it; any other folder of that name is left alone. */
	static final String MARKER = "w3-storage-copy.txt";
	private static final List<String> DATA_FOLDERS = List.of("config", "data", "indices");
	private static final int BUFFER = 1 << 20;

	public static final class Plan {
		private final Path install;
		private final List<Path> files;
		private final long totalBytes;

		Plan(final Path install, final List<Path> files, final long totalBytes) {
			this.install = install;
			this.files = files;
			this.totalBytes = totalBytes;
		}

		public List<Path> getFiles() {
			return this.files;
		}

		public long getTotalBytes() {
			return this.totalBytes;
		}

		public int getFileCount() {
			return this.files.size();
		}
	}

	private StorageCopy() {
	}

	/** True for a CASC game the launcher can use in place: 1.31 and newer (1.30 keeps the older layout). */
	public static boolean isSupported(final Analysis analysis) {
		if (analysis.isOldGame()) {
			return false;
		}
		final String[] parts = analysis.getVersion().split("\\.");
		try {
			final int major = Integer.parseInt(parts[0]);
			return (major > 1) || ((major == 1) && (parts.length > 1) && (Integer.parseInt(parts[1]) >= 31));
		} catch (final NumberFormatException e) {
			return false;
		}
	}

	/** The files to copy, relative to the install, with their total size. */
	public static Plan plan(final Path install) throws IOException {
		final List<Path> files = new ArrayList<>();
		files.add(install.relativize(install.resolve(GameInstall.BUILD_INFO)));
		for (final String name : DATA_FOLDERS) {
			final Path folder = install.resolve(GameInstall.DATA).resolve(name);
			if (!Files.isDirectory(folder)) {
				continue;
			}
			try (Stream<Path> walk = Files.walk(folder)) {
				walk.filter(Files::isRegularFile).map(install::relativize).forEach(files::add);
			}
		}
		Collections.sort(files);
		long total = 0;
		for (final Path file : files) {
			total += Files.size(install.resolve(file));
		}
		return new Plan(install, Collections.unmodifiableList(files), total);
	}

	/** Where the copy goes inside the chosen folder. */
	public static Path target(final Path outputFolder) {
		return outputFolder.resolve(FOLDER_NAME);
	}

	/**
	 * Copies into "Warcraft III.part" beside the target, reads every file back against the CRC taken while copying,
	 * opens the copy as a game storage, and only then puts it in place of the target.
	 */
	public static Path copy(final Plan plan, final Path outputFolder, final Progress progress, final AppLog log)
			throws PackException, PackCancelledException, IOException {
		progress.setPhase(Progress.Phase.CHECK_INSTALL);
		GameInstall.checkOutput(outputFolder, plan.install, plan.totalBytes);
		final Path target = target(outputFolder);
		if (Files.exists(target) && !Files.isRegularFile(target.resolve(MARKER))) {
			throw new PackException(PackException.Kind.BAD_OUTPUT, "There is already a folder named \"" + FOLDER_NAME
					+ "\" here that this tool did not make. Pick another place, or move that folder away.");
		}
		final Map<String, String> before = GameInstall.snapshot(plan.install);
		final Path part = outputFolder.resolve(FOLDER_NAME + ".part");
		deleteTree(part);
		boolean success = false;
		try {
			progress.setPhase(Progress.Phase.COPY);
			final long[] crcs = new long[plan.files.size()];
			for (int i = 0; i < plan.files.size(); i++) {
				final Path relative = plan.files.get(i);
				progress.setCurrentFile(relative.toString());
				final Path to = part.resolve(relative.toString());
				Files.createDirectories(to.getParent());
				crcs[i] = copyFile(plan.install.resolve(relative), to, progress);
				progress.fileCopied(0);
			}
			progress.setPhase(Progress.Phase.VERIFY);
			for (int i = 0; i < plan.files.size(); i++) {
				final Path relative = plan.files.get(i);
				progress.setCurrentFile(relative.toString());
				if (crc(part.resolve(relative.toString()), progress) != crcs[i]) {
					throw new PackException(PackException.Kind.UNKNOWN_FORMAT,
							relative + " reads back different from the game's file. Check the drive, then try again.");
				}
			}
			if (!before.equals(GameInstall.snapshot(plan.install))) {
				throw new PackException(PackException.Kind.GAME_CHANGED,
						"The game install changed during the copy, so the copy can't be trusted and was deleted. "
								+ "Press Try again.");
			}
			try (CascGameStorage storage = new CascGameStorage(part)) {
				log.info("copy opens as version " + storage.getVersion() + ", " + storage.listEntries().size()
						+ " entries");
			}
			Files.write(part.resolve(MARKER), ("Copy of the game's storage made by " + AppInfo.NAME + " "
					+ AppInfo.version() + ". Personal copy, do not share.\n").getBytes(StandardCharsets.UTF_8));
			deleteTree(target);
			Files.move(part, target, StandardCopyOption.ATOMIC_MOVE);
			progress.setPhase(Progress.Phase.DONE);
			success = true;
			return target;
		} finally {
			if (!success) {
				deleteTree(part);
			}
		}
	}

	private static long copyFile(final Path from, final Path to, final Progress progress)
			throws IOException, PackCancelledException {
		final CRC32 crc = new CRC32();
		final byte[] buffer = new byte[BUFFER];
		try (InputStream in = Files.newInputStream(from); OutputStream out = Files.newOutputStream(to)) {
			int read;
			while ((read = in.read(buffer)) != -1) {
				progress.checkCancelled();
				crc.update(buffer, 0, read);
				out.write(buffer, 0, read);
				progress.bytesCopied(read);
			}
		}
		return crc.getValue();
	}

	private static long crc(final Path file, final Progress progress) throws IOException, PackCancelledException {
		final CRC32 crc = new CRC32();
		final byte[] buffer = new byte[BUFFER];
		try (InputStream in = Files.newInputStream(file)) {
			int read;
			while ((read = in.read(buffer)) != -1) {
				progress.checkCancelled();
				crc.update(buffer, 0, read);
				progress.bytesVerified(read);
			}
		}
		return crc.getValue();
	}

	static void deleteTree(final Path folder) throws IOException {
		if (!Files.exists(folder)) {
			return;
		}
		try (Stream<Path> walk = Files.walk(folder)) {
			for (final Path path : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
				Files.delete(path);
			}
		}
	}
}
