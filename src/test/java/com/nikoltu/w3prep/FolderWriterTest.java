package com.nikoltu.w3prep;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FolderWriterTest {
	private static final int UNITS = 40;

	@TempDir
	Path temp;

	private static FakeStorage storage() {
		final FakeStorage storage = FakeStorage.classic();
		for (int i = 0; i < UNITS; i++) {
			storage.add("war3.w3mod\\units\\human\\footman\\footman" + i + ".mdx", "model " + i);
		}
		return storage;
	}

	private static PackPlan plan(final GameStorage storage) throws Exception {
		return new PackPlanner(storage.listEntries(), storage.getVersion(), storage).planClassic(PackOptions.defaults());
	}

	/** Reads through the storage and cancels the build after a number of reads, as a user or the system would. */
	private static FolderWriter.StorageFactory cancelling(final GameStorage storage, final Progress progress,
			final int reads, final AtomicInteger count) {
		return () -> new GameStorage() {
			@Override
			public String getVersion() {
				return storage.getVersion();
			}

			@Override
			public List<StorageEntry> listEntries() throws IOException {
				return storage.listEntries();
			}

			@Override
			public byte[] read(final String path) throws IOException {
				if (count.incrementAndGet() >= reads) {
					progress.cancel();
				}
				return storage.read(path);
			}

			@Override
			public void close() {
			}
		};
	}

	private static Progress progress(final PackPlan plan) {
		return new Progress(plan.getTotalBytes(), plan.getFileCount(), false);
	}

	@Test
	void writesEveryFileThenTheListAndTheMarker() throws Exception {
		final FakeStorage storage = storage();
		final PackPlan plan = plan(storage);
		final Path target = this.temp.resolve("data");
		final PackWriter.Written written = FolderWriter.write(plan, () -> storage, 3, target, progress(plan), false);
		assertTrue(written.getFailures().isEmpty());
		final Path staging = FolderWriter.stagingFor(target);
		for (final PlanEntry entry : plan.getEntries()) {
			assertTrue(Files.isRegularFile(staging.resolve(entry.getZipPath())), entry.getZipPath());
		}
		assertArrayEquals("model 7".getBytes(StandardCharsets.UTF_8),
				Files.readAllBytes(staging.resolve("units/human/footman/footman7.mdx")));
		final List<String> list = Files.readAllLines(staging.resolve(PackageManifest.FILE_LIST));
		// every entry but the list itself, the manifest and the marker
		assertEquals(plan.getEntries().size() - 3, list.size());
		assertTrue(list.contains("units/unitdata.slk 9 " + String.format("%08x", crc("unit data"))));
		final String manifest = new String(Files.readAllBytes(staging.resolve(PackageManifest.MANIFEST)),
				StandardCharsets.UTF_8);
		assertTrue(manifest.startsWith("format=2\npacker=w3-packer "), manifest);
		assertTrue(manifest.contains("\nrules=classic=1\nsource=casc\ngameVersion=9.9.9.12345\nsourceBuild=12345\n"),
				manifest);
		assertTrue(manifest.contains("\nentries=" + plan.getEntries().size() + "\n"), manifest);
		assertTrue(manifest.endsWith(String.format("checksum=crc32:%08x%n", crc(String.join("\n", list) + "\n"))
				.replace("\r", "")), manifest);
		assertFalse(Files.exists(staging.resolve(FolderWriter.JOURNAL)));
		assertFalse(Files.exists(staging.resolve(FolderWriter.PLAN)));

		FolderWriter.commit(target);
		assertTrue(Files.isRegularFile(target.resolve("w3-datapacker.txt")));
		assertFalse(Files.exists(staging));
	}

	@Test
	void aStoppedBuildGoesOnWhereItStopped() throws Exception {
		final FakeStorage storage = storage();
		final PackPlan plan = plan(storage);
		final Path target = this.temp.resolve("data");
		final Progress first = progress(plan);
		final AtomicInteger reads = new AtomicInteger();
		assertThrows(PackCancelledException.class,
				() -> FolderWriter.write(plan, cancelling(storage, first, 10, reads), 1, target, first, false));
		assertFalse(Files.exists(FolderWriter.stagingFor(target).resolve("w3-datapacker.txt")));

		final FolderWriter.Status status = FolderWriter.status(target, plan);
		assertEquals(FolderWriter.State.CONTINUE, status.getState());
		assertEquals(10, status.getDoneFiles());
		assertTrue(FolderWriter.neededBytes(target, plan) < (plan.getTotalBytes() + FolderWriter.SPARE_BYTES));

		final AtomicInteger again = new AtomicInteger();
		final Progress second = progress(plan);
		FolderWriter.write(plan, cancelling(storage, second, Integer.MAX_VALUE, again), 2, target, second, false);
		final int gameFiles = (int) plan.getEntries().stream().filter(entry -> !entry.isInline()).count();
		assertEquals(gameFiles - 10, again.get());
		assertEquals(plan.getFileCount(), second.getCopiedFiles());
	}

	@Test
	void aDamagedFileFromTheStoppedBuildIsWrittenAgain() throws Exception {
		final FakeStorage storage = storage();
		final PackPlan plan = plan(storage);
		final Path target = this.temp.resolve("data");
		final Progress first = progress(plan);
		assertThrows(PackCancelledException.class, () -> FolderWriter.write(plan,
				cancelling(storage, first, 5, new AtomicInteger()), 1, target, first, false));
		final Path staging = FolderWriter.stagingFor(target);
		final String lastLine = Files.readAllLines(staging.resolve(FolderWriter.JOURNAL)).get(4);
		final Path damaged = staging.resolve(lastLine.substring(0, lastLine.indexOf('\t')));
		Files.write(damaged, "broken".getBytes(StandardCharsets.UTF_8));
		Files.write(staging.resolve("units/left-over.mdx.part"), new byte[] { 1 });

		assertEquals(5, FolderWriter.status(target, plan).getDoneFiles());
		final PackWriter.Written written = FolderWriter.write(plan, () -> storage, 2, target, progress(plan), false);
		assertTrue(written.getFailures().isEmpty());
		assertFalse(Files.exists(staging.resolve("units/left-over.mdx.part")));
		assertFalse("broken".equals(new String(Files.readAllBytes(damaged), StandardCharsets.UTF_8)));
	}

	@Test
	void aBuildOfAnotherPlanStartsOver() throws Exception {
		final FakeStorage storage = storage();
		final PackPlan plan = plan(storage);
		final Path target = this.temp.resolve("data");
		final Progress first = progress(plan);
		assertThrows(PackCancelledException.class, () -> FolderWriter.write(plan,
				cancelling(storage, first, 5, new AtomicInteger()), 1, target, first, false));

		final FakeStorage changed = storage().add("war3.w3mod\\units\\orc\\grunt\\grunt.mdx", "grunt");
		final PackPlan other = plan(changed);
		assertEquals(FolderWriter.State.STALE, FolderWriter.status(target, other).getState());
		final AtomicInteger reads = new AtomicInteger();
		FolderWriter.write(other, cancelling(changed, progress(other), Integer.MAX_VALUE, reads), 2, target,
				progress(other), false);
		assertEquals(other.getEntries().stream().filter(entry -> !entry.isInline()).count(), reads.get());
	}

	@Test
	void anUnreadableFileStopsTheBuildAndKeepsWhatWasWritten() throws Exception {
		final FakeStorage storage = storage().breakFile("war3.w3mod\\units\\human\\footman\\footman3.mdx");
		final PackPlan plan = plan(storage);
		final Path target = this.temp.resolve("data");
		final PackWriter.Written written = FolderWriter.write(plan, () -> storage, 1, target, progress(plan), false);
		assertEquals(1, written.getFailures().size());
		assertFalse(Files.exists(FolderWriter.stagingFor(target).resolve("w3-datapacker.txt")));
		assertEquals(FolderWriter.State.CONTINUE, FolderWriter.status(target, plan).getState());
	}

	private static long crc(final String text) {
		final java.util.zip.CRC32 crc = new java.util.zip.CRC32();
		crc.update(text.getBytes(StandardCharsets.UTF_8));
		return crc.getValue();
	}
}
