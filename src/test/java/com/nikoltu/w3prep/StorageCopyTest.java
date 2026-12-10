package com.nikoltu.w3prep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StorageCopyTest {
	@TempDir
	Path temp;

	private Path install() throws Exception {
		final Path install = Files.createDirectories(this.temp.resolve("game"));
		Files.write(install.resolve(".build.info"), new byte[3]);
		Files.write(Files.createDirectories(install.resolve("Data/config/ab")).resolve("abcd"), new byte[5]);
		Files.write(Files.createDirectories(install.resolve("Data/data")).resolve("data.000"), new byte[7]);
		Files.write(Files.createDirectories(install.resolve("Data/indices")).resolve("x.index"), new byte[11]);
		Files.write(Files.createDirectories(install.resolve("Data/ecache")).resolve("cache"), new byte[13]);
		Files.write(Files.createDirectories(install.resolve("_retail_")).resolve("Warcraft III.exe"), new byte[17]);
		return install;
	}

	@Test
	void onlyTheStorageIsCopiedNotThePrograms() throws Exception {
		final StorageCopy.Plan plan = StorageCopy.plan(install());
		final List<String> names = plan.getFiles().stream().map(path -> path.toString().replace('\\', '/'))
				.collect(Collectors.toList());
		assertEquals(List.of(".build.info", "Data/config/ab/abcd", "Data/data/data.000", "Data/indices/x.index"),
				names);
		assertEquals(3 + 5 + 7 + 11, plan.getTotalBytes());
	}

	@Test
	void aFolderOfThatNameTheToolDidNotMakeIsLeftAlone() throws Exception {
		final StorageCopy.Plan plan = StorageCopy.plan(install());
		final Path output = Files.createDirectories(this.temp.resolve("out"));
		Files.write(Files.createDirectories(output.resolve(StorageCopy.FOLDER_NAME)).resolve("mine.txt"), new byte[1]);
		final PackException error = assertThrows(PackException.class,
				() -> StorageCopy.copy(plan, output, new Progress(1, 1, false), AppLog.open(false)));
		assertEquals(PackException.Kind.BAD_OUTPUT, error.getKind());
		assertEquals(1, Files.size(output.resolve(StorageCopy.FOLDER_NAME).resolve("mine.txt")));
	}

	@Test
	void theTargetIsNamedAfterTheGameFolder() {
		assertEquals(Paths.get("out", "Warcraft III"), StorageCopy.target(Paths.get("out")));
	}
}
