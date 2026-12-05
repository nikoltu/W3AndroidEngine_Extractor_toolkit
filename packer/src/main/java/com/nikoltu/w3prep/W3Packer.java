package com.nikoltu.w3prep;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Path;

/**
 * The library's entry points for a launcher that makes the game data from the user's own game:
 * {@link #open} the game, {@link #planClassic} the package, show {@link #status} and {@link #neededBytes},
 * {@link #write} it into a folder (going on from a stopped build), then {@link #commit} it. Progress and cancelling go
 * through {@link Progress}. Every call blocks; run them off the UI thread.
 */
public final class W3Packer {
	/** Room for the system besides each worker, used by {@link #suggestedWorkers}. */
	static final long BYTES_PER_WORKER = 300L << 20;
	static final long SYSTEM_RESERVE = 1536L << 20;
	public static final int MAX_WORKERS = 3;

	private W3Packer() {
	}

	/** The user's game: an old game's folder with war3.mpq (1.00–1.29) or a Reforged install with .build.info. */
	public static final class Source implements Closeable {
		private final FolderAccess folder;
		private final GameStorage storage;

		Source(final FolderAccess folder, final GameStorage storage) {
			this.folder = folder;
			this.storage = storage;
		}

		/** The game's folder as a path, or null when it was opened through a document tree. */
		public Path getFolder() {
			return this.folder.toPath();
		}

		public FolderAccess getAccess() {
			return this.folder;
		}

		/** "mpq" or "casc". */
		public String getKind() {
			return this.storage.getSource() != null ? this.storage.getSource() : "casc";
		}

		/** "1.27.1.7085", or "unknown". */
		public String getGameVersion() {
			return this.storage.getVersion();
		}

		/** The game's language ("esES") when the game names it, else null; the plan picks one then. */
		public String getLocale() {
			return this.storage.getLocale();
		}

		GameStorage getStorage() {
			return this.storage;
		}

		@Override
		public void close() throws IOException {
			this.storage.close();
		}
	}

	public static Source open(final Path folder) throws PackException, IOException {
		return open(FolderAccess.of(folder));
	}

	/**
	 * Opens a game through any folder access, such as a picked document tree on Android. An old game (MPQ) is read
	 * through the access alone; a Reforged install needs a folder with a path.
	 */
	public static Source open(final FolderAccess folder) throws PackException, IOException {
		final GameStorage storage = openStorage(folder);
		try {
			storage.listEntries();
		} catch (final IOException | RuntimeException e) {
			storage.close();
			throw e;
		}
		return new Source(folder, storage);
	}

	private static GameStorage openStorage(final FolderAccess folder) throws PackException, IOException {
		if (OldInstall.isOldGame(folder)) {
			return MpqGameStorage.open(folder);
		}
		final FolderAccess.Child buildInfo = folder.child(".build.info");
		if ((buildInfo != null) && !buildInfo.isFolder()) {
			final Path path = folder.toPath();
			if (path == null) {
				throw new PackException(PackException.Kind.NOT_AN_INSTALL,
						"This is a Reforged install. It is read in place from its folder path, not through a picked "
								+ "folder.");
			}
			return new CascGameStorage(path);
		}
		throw new PackException(PackException.Kind.NOT_AN_INSTALL,
				"This folder has neither war3.mpq nor .build.info. Pick the Warcraft III folder.");
	}

	/** The Classic package of this game: what will be written, how many files and bytes. */
	public static PackPlan planClassic(final Source source, final PackOptions options)
			throws PackException, IOException {
		final GameStorage storage = source.getStorage();
		return new PackPlanner(storage.listEntries(), storage.getVersion(), storage).planClassic(options);
	}

	/** Whether a build into this target stopped part way, and how far it got. */
	public static FolderWriter.Status status(final Path target, final PackPlan plan) throws IOException {
		return FolderWriter.status(target, plan);
	}

	/** The free space the build still needs beside the target. */
	public static long neededBytes(final Path target, final PackPlan plan) throws IOException {
		return FolderWriter.neededBytes(target, plan);
	}

	/** 1 to {@link #MAX_WORKERS} workers for this much free memory, or 0 when the device has too little. */
	public static int suggestedWorkers(final long freeMemoryBytes) {
		final long spare = freeMemoryBytes - SYSTEM_RESERVE;
		if (spare < BYTES_PER_WORKER) {
			return 0;
		}
		return (int) Math.min(MAX_WORKERS, spare / BYTES_PER_WORKER);
	}

	/**
	 * Writes the package into "&lt;target&gt;.importing" beside the target and reads every file back. The first
	 * worker reads through the opened source; each further worker opens the game again, as one storage reads through
	 * one file channel. Cancelling through the progress, or the process dying, keeps what was written for the next
	 * call with the same plan. Failures that the plan cannot do without come back in the result, with nothing
	 * committed.
	 */
	public static PackWriter.Written write(final Source source, final PackPlan plan, final Path target,
			final int workers, final Progress progress) throws IOException, PackException, PackCancelledException {
		final java.util.concurrent.atomic.AtomicBoolean firstTaken = new java.util.concurrent.atomic.AtomicBoolean();
		final FolderWriter.StorageFactory storages = () -> {
			if (firstTaken.compareAndSet(false, true)) {
				return new Borrowed(source.getStorage());
			}
			final GameStorage storage = openStorage(source.getAccess());
			storage.listEntries();
			return storage;
		};
		progress.setPhase(Progress.Phase.COPY);
		final PackWriter.Written written = FolderWriter.write(plan, storages, workers, target, progress, false);
		if (written.getFailures().isEmpty()) {
			progress.setPhase(Progress.Phase.DONE);
		}
		return written;
	}

	/** What a launch finds at a pointer: the game as it was, updated by its launcher, gone, or no pointer. */
	public enum PointerState {
		OK, UPDATED, MOVED, BROKEN
	}

	/**
	 * What the launcher shows about the game, from its indexes alone (seconds): version, language, edition, graphics
	 * sets, sizes and problems. A CASC game (1.30 and newer) is used in place, so this, {@link #verify} and
	 * {@link #writePointer} are all an import does for it.
	 */
	public static SourceInfo describe(final Source source) throws IOException {
		return SourceCheck.describe(source.getStorage());
	}

	/** Reads the game's files with their hashes, as many as the level asks; see {@link Verification.Level}. */
	public static Verification verify(final Source source, final Verification.Level level, final Progress progress)
			throws IOException, PackCancelledException {
		return SourceCheck.verify(source.getStorage(), level, progress);
	}

	/** As {@link #verify(Source, Verification.Level, Progress)}, reusing what {@link #describe} already returned. */
	public static Verification verify(final Source source, final SourceInfo described, final Verification.Level level,
			final Progress progress) throws IOException, PackCancelledException {
		return SourceCheck.verify(source.getStorage(), described, level, progress);
	}

	/**
	 * Writes "w3-package.txt" with kind=pointer into the target folder: where the CASC game is and what it held when
	 * checked. Nothing else is written; the engine reads the game in place.
	 */
	public static void writePointer(final Source source, final SourceInfo info, final Verification verification,
			final Path target) throws IOException {
		if (!"casc".equals(info.getKind()) || (source.getFolder() == null)) {
			throw new IllegalArgumentException("A pointer is written for a CASC game with a folder path only.");
		}
		SourceCheck.writePointer(info, verification, source.getFolder(), target);
	}

	/**
	 * The cheap check at each launch: reads only the pointer and the game's ".build.info". UPDATED means the game
	 * launcher changed the game since; describe and verify it again (QUICK), then write the pointer again.
	 */
	public static PointerState checkPointer(final Path target) {
		return SourceCheck.checkPointer(target);
	}

	/** Puts the finished package in place of the target; the old data is removed only after the swap. */
	public static void commit(final Path target) throws IOException {
		FolderWriter.commit(target);
	}

	/** The source's own storage, lent to the first worker, which must not close it. */
	private static final class Borrowed implements GameStorage {
		private final GameStorage storage;

		Borrowed(final GameStorage storage) {
			this.storage = storage;
		}

		@Override
		public String getVersion() {
			return this.storage.getVersion();
		}

		@Override
		public java.util.List<StorageEntry> listEntries() throws IOException {
			return this.storage.listEntries();
		}

		@Override
		public byte[] read(final String path) throws IOException {
			return this.storage.read(path);
		}

		@Override
		public void close() {
		}
	}
}
