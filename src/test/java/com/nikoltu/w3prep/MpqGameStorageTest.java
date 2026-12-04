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
