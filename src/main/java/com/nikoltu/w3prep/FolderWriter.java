package com.nikoltu.w3prep;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.CRC32;

import com.hiveworkshop.blizzard.casc.nio.DataNotLocalException;

/**
 * Writes a package as a plain folder, the form the engine reads on a phone, so a build can stop at any file and go
 * on later: each file is written under a temporary name and renamed, then noted in a journal; a later run with the
 * same plan skips what the journal holds. The files are written into a staging folder beside the target, and only a
 * finished, checked folder replaces the target.
 */
public final class FolderWriter {
	static final String STAGING_SUFFIX = ".importing";
	static final String OLD_SUFFIX = ".old";
	static final String JOURNAL = ".w3-build-journal";
	static final String PLAN = ".w3-build-plan";
	static final String FILE_LIST = "w3-package-files.txt";
	private static final String PART_SUFFIX = ".part";
	/** How many of the last journal entries are read back before going on, in case the device lost them. */
	static final int RECHECK = 20;
	/** Room kept free beyond the package, as the engine's import keeps it. */
	static final long SPARE_BYTES = 64L << 20;

	/** Opens one storage for one worker: game storages read through one channel and are not shared. */
	public interface StorageFactory {
		GameStorage open() throws IOException, PackException;
	}

	public enum State {
		/** No build was started for this target. */
		NONE,
		/** A build of the same plan stopped part way; it can go on. */
		CONTINUE,
		/** A build of another plan (other source, options or tool) stopped; it must start over. */
		STALE
	}

	public static final class Status {
		private final State state;
		private final int doneFiles;
		private final long doneBytes;

		Status(final State state, final int doneFiles, final long doneBytes) {
			this.state = state;
			this.doneFiles = doneFiles;
			this.doneBytes = doneBytes;
		}

		public State getState() {
			return this.state;
		}

		public int getDoneFiles() {
			return this.doneFiles;
		}

		public long getDoneBytes() {
			return this.doneBytes;
		}
	}

	private FolderWriter() {
	}

	public static Path stagingFor(final Path target) {
		return target.resolveSibling(target.getFileName() + STAGING_SUFFIX);
	}

	public static Status status(final Path target, final PackPlan plan) throws IOException {
		final Path staging = stagingFor(target);
		if (!Files.isDirectory(staging)) {
			return new Status(State.NONE, 0, 0);
		}
		final Path planFile = staging.resolve(PLAN);
		if (!Files.isRegularFile(planFile) || !planHash(plan).equals(readText(planFile).trim())) {
			return new Status(State.STALE, 0, 0);
		}
		final Map<String, WrittenFile> done = readJournal(staging);
		long bytes = 0;
		for (final WrittenFile file : done.values()) {
			bytes += file.getSize();
		}
		return new Status(State.CONTINUE, done.size(), bytes);
	}

	/** The free space the build still needs at the target: what is not written yet, plus the spare room. */
	public static long neededBytes(final Path target, final PackPlan plan) throws IOException {
		final Status status = status(target, plan);
		final long done = status.getState() == State.CONTINUE ? status.getDoneBytes() : 0;
		return Math.max(0, plan.getTotalBytes() - done) + SPARE_BYTES;
	}

	/**
	 * Writes the plan into the staging folder with the given number of workers, goes on from a stopped build of the
	 * same plan, and reads every file back. Inline entries (the marker last) are written after all game files, so a
	 * folder with a marker is always complete. Cancelling keeps the staging folder for a later run.
	 */
	public static PackWriter.Written write(final PackPlan plan, final StorageFactory storages, final int workers,
			final Path target, final Progress progress, final boolean allowMissing)
			throws IOException, PackException, PackCancelledException {
		final Path staging = stagingFor(target);
		final String hash = planHash(plan);
		final Map<String, WrittenFile> done = prepare(staging, hash);

		final List<PlanEntry> gameFiles = new ArrayList<>();
		final List<PlanEntry> inline = new ArrayList<>();
		for (final PlanEntry entry : plan.getEntries()) {
			if (entry.isInline()) {
				inline.add(entry);
			} else if (done.containsKey(entry.getZipPath())) {
				progress.fileCopied(entry.getSize());
			} else {
				gameFiles.add(entry);
			}
		}

		final List<ReadFailure> failures = Collections.synchronizedList(new ArrayList<>());
		final List<ReadFailure> notDownloaded = Collections.synchronizedList(new ArrayList<>());
		try (BufferedWriter journal = Files.newBufferedWriter(staging.resolve(JOURNAL), StandardCharsets.UTF_8,
				StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
			final AtomicInteger next = new AtomicInteger();
			final int count = Math.max(1, Math.min(workers, gameFiles.size()));
			final ExecutorService pool = Executors.newFixedThreadPool(count);
			try {
				final List<Future<Void>> results = new ArrayList<>();
				for (int worker = 0; worker < count; worker++) {
					results.add(pool.submit(() -> {
						try (GameStorage storage = storages.open()) {
							for (int index; (index = next.getAndIncrement()) < gameFiles.size();) {
								if (progress.isCancelled() || (!failures.isEmpty() && !allowMissing)) {
									return null;
								}
								final PlanEntry entry = gameFiles.get(index);
								progress.setCurrentFile(entry.getSourcePath());
								final byte[] data;
								try {
									data = storage.read(entry.getSourcePath());
								} catch (final DataNotLocalException e) {
									notDownloaded.add(new ReadFailure(entry.getZipPath(), "not downloaded by the game yet"));
									progress.fileCopied(entry.getSize());
									continue;
								} catch (final IOException | RuntimeException e) {
									failures.add(new ReadFailure(entry.getZipPath(), PackWriter.describe(e)));
									progress.fileCopied(entry.getSize());
									continue;
								}
								final WrittenFile file = writeFile(staging, entry, data);
								synchronized (journal) {
									journal.write(journalLine(file));
									journal.newLine();
									journal.flush();
									done.put(file.getZipPath(), file);
								}
								progress.fileCopied(entry.getSize());
							}
						}
						return null;
					}));
				}
				for (final Future<Void> result : results) {
					result.get();
				}
			} catch (final ExecutionException e) {
				final Throwable cause = e.getCause();
				if (cause instanceof IOException) {
					throw (IOException) cause;
				}
				if (cause instanceof PackException) {
					throw (PackException) cause;
				}
				throw new IOException("a worker failed: " + cause, cause);
			} catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new PackCancelledException();
			} finally {
				pool.shutdownNow();
			}
		}
		progress.checkCancelled();
		if (!failures.isEmpty() && !allowMissing) {
			return new PackWriter.Written(new ArrayList<>(done.values()), failures, notDownloaded);
		}

		final List<WrittenFile> files = new ArrayList<>(done.values());
		final List<PlanEntry> marker = new ArrayList<>();
		for (final PlanEntry entry : inline) {
			if (isMarker(entry)) {
				marker.add(entry);
			} else {
				files.add(writeFile(staging, entry, entry.getInlineContent()));
			}
		}
		files.sort((a, b) -> a.getZipPath().compareTo(b.getZipPath()));
		writeAtomically(staging.resolve(FILE_LIST), fileList(files).getBytes(StandardCharsets.UTF_8));
		for (final PlanEntry entry : marker) {
			files.add(writeFile(staging, entry, entry.getInlineContent()));
		}

		progress.setPhase(Progress.Phase.VERIFY);
		verify(staging, files, progress);
		Files.deleteIfExists(staging.resolve(JOURNAL));
		Files.deleteIfExists(staging.resolve(PLAN));
		return new PackWriter.Written(files, failures, notDownloaded);
	}

	/** Replaces the target with the finished staging folder; the old target is removed only after the swap. */
	public static void commit(final Path target) throws IOException {
		final Path staging = stagingFor(target);
		final Path old = target.resolveSibling(target.getFileName() + OLD_SUFFIX);
		deleteTree(old);
		if (Files.exists(target)) {
			move(target, old);
		}
		move(staging, target);
		deleteTree(old);
	}

	private static Map<String, WrittenFile> prepare(final Path staging, final String hash) throws IOException {
		final Path planFile = staging.resolve(PLAN);
		if (Files.isDirectory(staging)
				&& (!Files.isRegularFile(planFile) || !hash.equals(readText(planFile).trim()))) {
			deleteTree(staging);
		}
		Files.createDirectories(staging);
		deleteParts(staging);
		if (!Files.isRegularFile(planFile)) {
			writeAtomically(planFile, hash.getBytes(StandardCharsets.UTF_8));
			return Collections.synchronizedMap(new LinkedHashMap<>());
		}
		final Map<String, WrittenFile> done = readJournal(staging);
		final List<String> paths = new ArrayList<>(done.keySet());
		for (int i = Math.max(0, paths.size() - RECHECK); i < paths.size(); i++) {
			final WrittenFile file = done.get(paths.get(i));
			if (!matches(staging.resolve(file.getZipPath()), file)) {
				done.remove(file.getZipPath());
			}
		}
		rewriteJournal(staging, done);
		return Collections.synchronizedMap(done);
	}

	private static WrittenFile writeFile(final Path staging, final PlanEntry entry, final byte[] data) throws IOException {
		final Path file = staging.resolve(entry.getZipPath());
		Files.createDirectories(file.getParent());
		writeAtomically(file, data);
		final CRC32 crc = new CRC32();
		crc.update(data);
		return new WrittenFile(entry.getZipPath(), entry.getLayer(), data.length, crc.getValue(), "");
	}

	private static void writeAtomically(final Path file, final byte[] data) throws IOException {
		final Path part = file.resolveSibling(file.getFileName() + PART_SUFFIX);
		try (OutputStream out = Files.newOutputStream(part)) {
			out.write(data);
		}
		move(part, file);
	}

	private static void move(final Path from, final Path to) throws IOException {
		try {
			Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (final AtomicMoveNotSupportedException e) {
			Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	static void verify(final Path folder, final List<WrittenFile> files, final Progress progress)
			throws IOException, PackException, PackCancelledException {
		for (final WrittenFile file : files) {
			progress.checkCancelled();
			progress.setCurrentFile(file.getZipPath());
			if (!matches(folder.resolve(file.getZipPath()), file)) {
				throw new PackException(PackException.Kind.WRITE_FAILED,
						"A file in the package does not match what was written: " + file.getZipPath()
								+ ". The storage may be failing.");
			}
			progress.bytesVerified(file.getSize());
		}
	}

	private static boolean matches(final Path path, final WrittenFile file) throws IOException {
		if (!Files.isRegularFile(path) || (Files.size(path) != file.getSize())) {
			return false;
		}
		final CRC32 crc = new CRC32();
		crc.update(Files.readAllBytes(path));
		return crc.getValue() == file.getCrc();
	}

	/** Identifies a plan: the same entries from the same sources give the same hash, so a build can go on. */
	static String planHash(final PackPlan plan) {
		final MessageDigest md5 = PackWriter.newMd5();
		for (final PlanEntry entry : plan.getEntries()) {
			md5.update(entry.getZipPath().getBytes(StandardCharsets.UTF_8));
			md5.update((byte) 0);
			if (entry.isInline()) {
				md5.update(entry.getInlineContent());
			} else {
				md5.update(entry.getSourcePath().getBytes(StandardCharsets.UTF_8));
				md5.update(Long.toString(entry.getSize()).getBytes(StandardCharsets.UTF_8));
			}
			md5.update((byte) 0);
		}
		return PackWriter.hex(md5.digest());
	}

	private static boolean isMarker(final PlanEntry entry) {
		final String name = entry.getZipPath().substring(entry.getZipPath().lastIndexOf('/') + 1);
		return name.startsWith("w3-datapacker");
	}

	static String journalLine(final WrittenFile file) {
		return file.getZipPath() + '\t' + file.getSize() + '\t' + Long.toHexString(file.getCrc());
	}

	static String fileList(final List<WrittenFile> files) {
		final StringBuilder text = new StringBuilder();
		for (final WrittenFile file : files) {
			text.append(file.getZipPath()).append(' ').append(file.getSize()).append(' ')
					.append(String.format("%08x", file.getCrc())).append('\n');
		}
		return text.toString();
	}

	private static Map<String, WrittenFile> readJournal(final Path staging) throws IOException {
		final Map<String, WrittenFile> done = new LinkedHashMap<>();
		final Path journal = staging.resolve(JOURNAL);
		if (!Files.isRegularFile(journal)) {
			return done;
		}
		for (final String line : Files.readAllLines(journal, StandardCharsets.UTF_8)) {
			final String[] parts = line.split("\t");
			if (parts.length != 3) {
				// a line cut off when the process died
				continue;
			}
			try {
				done.put(parts[0], new WrittenFile(parts[0], "", Long.parseLong(parts[1]),
						Long.parseLong(parts[2], 16), ""));
			} catch (final NumberFormatException e) {
				continue;
			}
		}
		return done;
	}

	private static void rewriteJournal(final Path staging, final Map<String, WrittenFile> done) throws IOException {
		final StringBuilder text = new StringBuilder();
		for (final WrittenFile file : done.values()) {
			text.append(journalLine(file)).append('\n');
		}
		writeAtomically(staging.resolve(JOURNAL), text.toString().getBytes(StandardCharsets.UTF_8));
	}

	private static String readText(final Path file) throws IOException {
		return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
	}

	private static void deleteParts(final Path folder) throws IOException {
		Files.walkFileTree(folder, new SimpleFileVisitor<Path>() {
			@Override
			public FileVisitResult visitFile(final Path file, final BasicFileAttributes attrs) throws IOException {
				if (file.getFileName().toString().endsWith(PART_SUFFIX)) {
					Files.delete(file);
				}
				return FileVisitResult.CONTINUE;
			}
		});
	}

	static void deleteTree(final Path folder) throws IOException {
		if (!Files.exists(folder)) {
			return;
		}
		Files.walkFileTree(folder, new SimpleFileVisitor<Path>() {
			@Override
			public FileVisitResult visitFile(final Path file, final BasicFileAttributes attrs) throws IOException {
				Files.delete(file);
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult postVisitDirectory(final Path dir, final IOException exc) throws IOException {
				Files.delete(dir);
				return FileVisitResult.CONTINUE;
			}
		});
	}
}
