package com.nikoltu.w3prep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SourceCheckTest {
	@TempDir
	Path temp;

	private static StorageEntry file(final String path, final boolean local) {
		return new StorageEntry(path, 100, local);
	}

	@Test
	void reforgedFilesSortIntoSetsAndLanguages() {
		final SourceCheck.Layout layout = SourceCheck.layout(Arrays.asList(file("war3.w3mod\\units\\unitdata.slk", true),
				file("war3.w3mod\\_hd.w3mod\\units\\a.mdx", true), file("war3.w3mod\\_de.w3mod\\units\\a.mdx", false),
				file("war3.w3mod\\_locales\\enus.w3mod\\ui\\a.txt", true), file("x86_64\\Warcraft III.exe", false)));
		assertEquals(1, layout.set("sd").size());
		assertEquals(1, layout.set("hd").size());
		assertEquals(1, layout.set("de").size());
		assertEquals(Collections.singleton("enus"), layout.locales.keySet());
		assertEquals(Collections.singletonList("war3.w3mod\\"), layout.classicRoots);
	}

	@Test
	void theOldArchiveFoldersOf130SortToo() {
		final SourceCheck.Layout layout = SourceCheck.layout(Arrays.asList(file("war3.mpq\\units\\unitdata.slk", true),
				file("deprecated.mpq\\objects\\a.mdx", true), file("enus-war3local.mpq\\sound\\a.wav", true),
				file("dede-war3local.mpq\\sound\\a.wav", false)));
		assertEquals(2, layout.set("sd").size());
		assertEquals(Arrays.asList("dede", "enus"), new ArrayList<>(layout.locales.keySet()));
		assertEquals(Collections.singletonList("war3.mpq\\"), layout.classicRoots);
	}

	@Test
	void missingClassicFilesBlockAndMissingSetFilesWarn() throws Exception {
		final List<StorageEntry> entries = new ArrayList<>(Arrays.asList(file("war3.w3mod\\units\\unitdata.slk", true),
				file("war3.w3mod\\scripts\\common.j", true), file("war3.w3mod\\scripts\\blizzard.j", true),
				file("war3.w3mod\\_hd.w3mod\\units\\a.mdx", false)));
		SourceInfo info = SourceCheck.describe(storage(entries));
		assertFalse(info.isBlocked());
		assertEquals("NOT_DOWNLOADED:1", info.getProblems().get(0).toString());
		assertEquals("sd,hd", info.getSetNames());

		entries.set(2, file("war3.w3mod\\scripts\\blizzard.j", false));
		info = SourceCheck.describe(storage(entries));
		assertTrue(info.isBlocked());
		assertTrue(info.getProblems().stream().anyMatch(p -> p.getCode() == SourceInfo.Problem.Code.REQUIRED_MISSING));

		final Verification sample = SourceCheck.verify(storage(entries), Verification.Level.SAMPLE,
				new Progress(1000, 4, false));
		assertEquals(2, sample.getChecked());
		assertTrue(sample.isBlocked());
	}

	@Test
	void anUnknownLayoutIsNotSupported() throws Exception {
		final SourceInfo info = SourceCheck.describe(storage(Collections.singletonList(file("data\\a.txt", true))));
		assertTrue(info.isBlocked());
		assertEquals(SourceInfo.Problem.Code.UNSUPPORTED_VERSION, info.getProblems().get(0).getCode());
	}

	@Test
	void thePointerTellsWhenTheGameChangedOrMoved() throws Exception {
		final Path game = Files.createDirectories(this.temp.resolve("game"));
		writeBuildInfo(game, "aaaa");
		final SourceInfo info = new SourceInfo("casc", "1.30.4.11274", "aaaa", "eu", "enUS",
				Collections.singletonList("enUS"), "roc+tft",
				Collections.singletonList(new SourceInfo.GraphicsSetInfo("sd", 1, 100, 100)), "movies", 1, 100, 100,
				Collections.emptyList());
		final Path target = this.temp.resolve("data");
		assertEquals(W3Packer.PointerState.BROKEN, W3Packer.checkPointer(target));
		SourceCheck.writePointer(info, null, game, target);

		final Map<String, String> fields = SourceCheck.readManifest(target.resolve(PackageManifest.MANIFEST));
		assertEquals("pointer", fields.get("kind"));
		assertEquals("2", fields.get("format"));
		assertEquals("11274", fields.get("sourceBuild"));
		assertEquals("sd", fields.get("sets"));
		assertEquals(game.toAbsolutePath().normalize().toString(), fields.get("location"));
		assertFalse(fields.containsKey("entries"));
		assertEquals(W3Packer.PointerState.OK, W3Packer.checkPointer(target));

		writeBuildInfo(game, "bbbb");
		assertEquals(W3Packer.PointerState.UPDATED, W3Packer.checkPointer(target));
		Files.delete(game.resolve(".build.info"));
		assertEquals(W3Packer.PointerState.MOVED, W3Packer.checkPointer(target));
	}

	private static void writeBuildInfo(final Path game, final String key) throws IOException {
		Files.write(game.resolve(".build.info"),
				("Branch!STRING:0|Active!DEC:1|Build Key!HEX:16|Version!STRING:0\n" + "eu|0|ffff|1.29\n" + "eu|1|"
						+ key + "|1.30.4.11274\n").getBytes(StandardCharsets.UTF_8));
	}

	private static GameStorage storage(final List<StorageEntry> entries) {
		return new GameStorage() {
			@Override
			public String getVersion() {
				return "3.0.1.24371";
			}

			@Override
			public List<StorageEntry> listEntries() {
				return entries;
			}

			@Override
			public byte[] read(final String path) throws IOException {
				for (final StorageEntry entry : entries) {
					if (entry.getPath().equals(path) && entry.isLocal()) {
						return new byte[(int) entry.getSize()];
					}
				}
				throw new IOException("data missing from storage");
			}

			@Override
			public void close() {
			}
		};
	}
}
