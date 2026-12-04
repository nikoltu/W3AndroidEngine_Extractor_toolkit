package com.nikoltu.w3prep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class W3PackerTest {
	@TempDir
	Path temp;

	@Test
	void aFolderWithoutAGameIsRefused() {
		final PackException error = assertThrows(PackException.class, () -> W3Packer.open(this.temp));
		assertEquals(PackException.Kind.NOT_AN_INSTALL, error.getKind());
	}

	@Test
	void theManifestTellsTheEditionAndFeatures() {
		final java.util.List<PlanEntry> roc = java.util.List.of(new PlanEntry("units/unitdata.slk", "a", "x", 1));
		assertEquals("roc", PackageManifest.edition(roc));
		assertEquals("roc+tft", PackageManifest.edition(java.util.List
				.of(new PlanEntry("_balance/custom_v1.w3mod/units/unitdata.slk", "a", "x", 1))));
		assertEquals("roc+tft",
				PackageManifest.edition(java.util.List.of(new PlanEntry("custom_v1/units/x.txt", "a", "x", 1))));
		assertEquals("reforgedUI,movies", PackageManifest.features(java.util.List.of(
				new PlanEntry("webui/a.png", "a", "x", 1), new PlanEntry("movies/intro.mp4", "b", "x", 1))));
		assertEquals("7085", PackageManifest.buildOf("1.27.1.7085"));
		assertEquals(null, PackageManifest.buildOf("dev"));
	}

	@Test
	void workersFollowFreeMemory() {
		assertEquals(0, W3Packer.suggestedWorkers(1L << 30));
		assertEquals(1, W3Packer.suggestedWorkers(2L << 30));
		assertEquals(3, W3Packer.suggestedWorkers(8L << 30));
	}

	@Test
	void plansWritesAndCommitsAClassicPackage() throws Exception {
		final FakeStorage storage = FakeStorage.classic();
		try (W3Packer.Source source = new W3Packer.Source(FolderAccess.of(this.temp), storage)) {
			final PackPlan plan = W3Packer.planClassic(source, PackOptions.defaults());
			final Path target = this.temp.resolve("data");
			assertEquals(FolderWriter.State.NONE, W3Packer.status(target, plan).getState());
			assertTrue(W3Packer.neededBytes(target, plan) > plan.getTotalBytes());
			final Progress progress = new Progress(plan.getTotalBytes(), plan.getFileCount(), false);
			assertTrue(W3Packer.write(source, plan, target, 1, progress).getFailures().isEmpty());
			assertEquals(Progress.Phase.DONE, progress.getPhase());
			W3Packer.commit(target);
			assertTrue(Files.isRegularFile(target.resolve(PackageManifest.MANIFEST)));
			assertTrue(Files.isRegularFile(target.resolve("units/unitdata.slk")));
		}
	}
}
