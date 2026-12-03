package com.nikoltu.w3prep;

import java.io.Closeable;
import java.io.IOException;
import java.util.List;

public interface GameStorage extends Closeable {
	String getVersion();

	List<StorageEntry> listEntries() throws IOException;

	byte[] read(String path) throws IOException;

	/** The language of the Classic files ("esES") when the storage knows it better than its file paths tell. */
	default String getLocale() {
		return null;
	}

	/** What the files were read from when not the current game's storage ("mpq"), for the package marker; or null. */
	default String getSource() {
		return null;
	}

	default List<String> getUnreadableNames() {
		return java.util.Collections.emptyList();
	}

	default BlockCheck calibrate(final List<String> samplePaths) {
		return BlockCheck.notAvailable();
	}
}
