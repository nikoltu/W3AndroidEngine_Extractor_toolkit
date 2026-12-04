package com.nikoltu.w3prep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MpqGameStorageTest {
	@TempDir
	Path temp;

	@Test
	void onlyTheShippedMapsAreTaken() {
		assertTrue(MpqGameStorage.isShippedMap("(2)BootyBay.w3m"));
		assertTrue(MpqGameStorage.isShippedMap("FrozenThrone\\(4)TwistedMeadows.w3x"));
		assertTrue(MpqGameStorage.isShippedMap("Scenario\\(2)Example.w3x"));
		assertFalse(MpqGameStorage.isShippedMap("Download\\custom.w3x"));
		assertFalse(MpqGameStorage.isShippedMap("MyProbes\\probe.w3x"));
		assertFalse(MpqGameStorage.isShippedMap("FrozenThrone\\readme.txt"));
	}

	@Test
	void theKnownNamesCoverAnArchiveWithoutItsOwnList() throws Exception {
		final List<String> names = OldInstall.knownNames();
		assertTrue(names.size() > 16000);
		assertTrue(names.contains("Units\\UnitData.slk"));
		assertTrue(names.contains("UI\\WorldEditGameStrings.txt"));
		assertTrue(names.stream().noneMatch(name -> name.startsWith("#") || name.endsWith("\r")));
	}

	@Test
	void versionComesFromTheFixedVersionBlock() throws Exception {
		final byte[] program = new byte[64];
		final byte[] block = { (byte) 0xBD, 0x04, (byte) 0xEF, (byte) 0xFE, 0, 0, 1, 0, 29, 0, 1, 0, 0x0F, 0x24, 2, 0 };
		System.arraycopy(block, 0, program, 21, block.length);
		assertEquals("1.29.2.9231", MpqGameStorage.fileVersion(program));
		assertNull(MpqGameStorage.fileVersion(new byte[64]));
		Files.write(this.temp.resolve("Warcraft III.exe"), program);
		assertEquals("1.29.2.9231", MpqGameStorage.readVersion(this.temp));
		assertEquals("unknown", MpqGameStorage.readVersion(this.temp.resolve("..").resolve("none")));
	}

	@Test
	void aMacInstallNamesItsVersionInTheBundle() throws Exception {
		final String plist = "<?xml version=\"1.0\"?>\n<plist><dict>\n<key>CFBundleShortVersionString</key>\n"
				+ "<string>1.27.0</string>\n<key>CFBundleVersion</key>\n<string>1.27.0.52240</string>\n</dict></plist>";
		assertEquals("1.27.0.52240", MpqGameStorage.plistVersion(plist));
		assertEquals("1.24.4",
				MpqGameStorage.plistVersion("<key>CFBundleShortVersionString</key><string>1.24.4</string>"));
		assertNull(MpqGameStorage.plistVersion("<key>CFBundleVersion</key><string>52240</string>"));
		final Path contents = Files.createDirectories(this.temp.resolve("Warcraft III.app").resolve("Contents"));
		Files.write(contents.resolve("Info.plist"), plist.getBytes(StandardCharsets.UTF_8));
		assertEquals("1.27.0.52240", MpqGameStorage.readVersion(withoutPath(this.temp)));
	}

	@Test
	void anOldGameIsFoundThroughAFolderWithoutAPath() throws Exception {
		assertFalse(OldInstall.isOldGame(withoutPath(this.temp)));
		Files.createDirectories(this.temp.resolve("War3.mpq"));
		assertFalse(OldInstall.isOldGame(withoutPath(this.temp)), "a folder of that name is no archive");
		Files.delete(this.temp.resolve("War3.mpq"));
		Files.write(this.temp.resolve("WAR3.MPQ"), new byte[0]);
		assertTrue(OldInstall.isOldGame(withoutPath(this.temp)));
	}

	@Test
	void reforgedNeedsAFolderWithAPath() throws Exception {
		Files.write(this.temp.resolve(".build.info"), new byte[0]);
		final PackException error = org.junit.jupiter.api.Assertions.assertThrows(PackException.class,
				() -> W3Packer.open(withoutPath(this.temp)));
		assertEquals(PackException.Kind.NOT_AN_INSTALL, error.getKind());
	}

	/** The folder as a picked document tree gives it: children and channels, no path. */
	static FolderAccess withoutPath(final Path folder) {
		final FolderAccess inner = FolderAccess.of(folder);
		return new FolderAccess() {
			@Override
			public List<Child> children() throws java.io.IOException {
				return inner.children();
			}

			@Override
			public FolderAccess folder(final String name) {
				return withoutPath(folder.resolve(name));
			}

			@Override
			public java.nio.channels.SeekableByteChannel open(final String name) throws java.io.IOException {
				return inner.open(name);
			}

			@Override
			public Path toPath() {
				return null;
			}

			@Override
			public String describe() {
				return "content://tree/game";
			}
		};
	}

	@Test
	void theStoragesLanguageNamesTheClassicPackage() throws Exception {
		final FakeStorage files = FakeStorage.classic();
		final GameStorage spanish = new GameStorage() {
			@Override
			public String getVersion() {
				return "1.27.1.7085";
			}

			@Override
			public String getLocale() {
				return "esES";
			}

			@Override
			public String getSource() {
				return "mpq";
			}

			@Override
			public List<StorageEntry> listEntries() {
				return files.listEntries();
			}

			@Override
			public byte[] read(final String path) throws java.io.IOException {
				return files.read(path);
			}

			@Override
			public void close() {
			}
		};
		final PackPlanner planner = new PackPlanner(spanish.listEntries(), spanish.getVersion(), spanish);
		assertEquals("eses", planner.getLocale());
		final List<PlanEntry> entries = planner.planClassic(PackOptions.defaults()).getEntries();
		final String marker = new String(entries.get(entries.size() - 1).getInlineContent(), StandardCharsets.UTF_8);
		assertTrue(marker.contains("gameVersion=1.27.1.7085\n"));
		assertTrue(marker.contains("locale=esES\nsource=mpq\nentries="));
		assertTrue(entries.stream().map(PlanEntry::getZipPath).collect(Collectors.toList())
				.contains("units/unitdata.slk"));
	}
}
