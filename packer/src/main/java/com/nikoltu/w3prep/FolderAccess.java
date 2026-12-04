package com.nikoltu.w3prep;

import java.io.IOException;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A folder of the user's game, read-only. A launcher on Android implements it over a picked document tree
 * (DocumentFile children, openFileDescriptor and a FileChannel), so a game without a file system path can be read.
 * {@link #of(Path)} gives one over a normal folder.
 */
public interface FolderAccess {
	/** A child of the folder: a file with its size, or a folder. */
	final class Child {
		private final String name;
		private final boolean folder;
		private final long size;

		public Child(final String name, final boolean folder, final long size) {
			this.name = name;
			this.folder = folder;
			this.size = size;
		}

		public String getName() {
			return this.name;
		}

		public boolean isFolder() {
			return this.folder;
		}

		/** The file's size in bytes; 0 for a folder. */
		public long getSize() {
			return this.size;
		}
	}

	/** The folder's children, in any order. */
	List<Child> children() throws IOException;

	/** The child folder of this exact name. */
	FolderAccess folder(String name) throws IOException;

	/** Opens the child file of this exact name for random-access reading. */
	SeekableByteChannel open(String name) throws IOException;

	/** The folder as a path when it has one, else null. */
	Path toPath();

	/** How to name the folder to the user, as a path or a document URI. */
	String describe();

	/** The child of this name in any letter case, or null. */
	default Child child(final String name) throws IOException {
		final String wanted = name.toLowerCase(Locale.ROOT);
		for (final Child child : children()) {
			if (wanted.equals(child.getName().toLowerCase(Locale.ROOT))) {
				return child;
			}
		}
		return null;
	}

	static FolderAccess of(final Path folder) {
		return new PathFolder(folder);
	}

	final class PathFolder implements FolderAccess {
		private final Path folder;

		PathFolder(final Path folder) {
			this.folder = folder;
		}

		@Override
		public List<Child> children() throws IOException {
			final List<Child> children = new ArrayList<>();
			try (DirectoryStream<Path> stream = Files.newDirectoryStream(this.folder)) {
				for (final Path child : stream) {
					final boolean isFolder = Files.isDirectory(child);
					children.add(new Child(child.getFileName().toString(), isFolder, isFolder ? 0 : Files.size(child)));
				}
			}
			return children;
		}

		@Override
		public FolderAccess folder(final String name) {
			return new PathFolder(this.folder.resolve(name));
		}

		@Override
		public SeekableByteChannel open(final String name) throws IOException {
			return Files.newByteChannel(this.folder.resolve(name), StandardOpenOption.READ);
		}

		@Override
		public Path toPath() {
			return this.folder;
		}

		@Override
		public String describe() {
			return this.folder.toString();
		}
	}
}
