package com.nikoltu.w3prep;

import java.util.Collections;
import java.util.List;

/**
 * What a launcher shows about the user's game before using it: version, language, edition, graphics sets, sizes and
 * problems. {@link W3Packer#describe} makes it from the game's indexes alone, without reading file contents.
 */
public final class SourceInfo {
	/** A problem found in the game; a blocking one means the game cannot be used as it is. */
	public static final class Problem {
		public enum Code {
			/** The game launcher has not downloaded part of the files yet. */
			NOT_DOWNLOADED,
			/** File names the storage keeps in a form that could not be read. */
			UNREADABLE_NAMES,
			/** File contents that do not match their hashes. */
			HASH_MISMATCH,
			/** Files that could not be read at all. */
			UNREADABLE_FILES,
			/** A file the engine cannot do without is missing. */
			REQUIRED_MISSING,
			/** The storage names no active build. */
			INACTIVE_BUILD,
			/** A version this library does not know how to use. */
			UNSUPPORTED_VERSION,
			/** An old game without The Frozen Throne (no war3x.mpq); the launcher supports The Frozen Throne only. */
			TFT_REQUIRED
		}

		private final Code code;
		private final boolean blocking;
		private final int count;
		private final String message;

		Problem(final Code code, final boolean blocking, final int count, final String message) {
			this.code = code;
			this.blocking = blocking;
			this.count = count;
			this.message = message;
		}

		public Code getCode() {
			return this.code;
		}

		public boolean isBlocking() {
			return this.blocking;
		}

		/** How many files the problem concerns; 0 when it is not about files. */
		public int getCount() {
			return this.count;
		}

		/** A sentence for the user, in English. */
		public String getMessage() {
			return this.message;
		}

		@Override
		public String toString() {
			return this.code + (this.blocking ? "!" : "") + (this.count > 0 ? ":" + this.count : "");
		}
	}

	/** One graphics set: "sd" (Classic), "hd" or "de" (the Reforged sets). */
	public static final class GraphicsSetInfo {
		private final String name;
		private final int files;
		private final long bytes;
		private final long localBytes;

		GraphicsSetInfo(final String name, final int files, final long bytes, final long localBytes) {
			this.name = name;
			this.files = files;
			this.bytes = bytes;
			this.localBytes = localBytes;
		}

		public String getName() {
			return this.name;
		}

		public int getFiles() {
			return this.files;
		}

		public long getBytes() {
			return this.bytes;
		}

		/** The bytes on this device; less than {@link #getBytes} when the game launcher has not downloaded them all. */
		public long getLocalBytes() {
			return this.localBytes;
		}

		public boolean isComplete() {
			return this.localBytes >= this.bytes;
		}
	}

	private final String kind;
	private final String gameVersion;
	private final String buildKey;
	private final String branch;
	private final String locale;
	private final List<String> locales;
	private final String edition;
	private final List<GraphicsSetInfo> sets;
	private final String features;
	private final int files;
	private final long totalBytes;
	private final long localBytes;
	private final List<Problem> problems;

	SourceInfo(final String kind, final String gameVersion, final String buildKey, final String branch,
			final String locale, final List<String> locales, final String edition, final List<GraphicsSetInfo> sets,
			final String features, final int files, final long totalBytes, final long localBytes,
			final List<Problem> problems) {
		this.kind = kind;
		this.gameVersion = gameVersion;
		this.buildKey = buildKey;
		this.branch = branch;
		this.locale = locale;
		this.locales = Collections.unmodifiableList(locales);
		this.edition = edition;
		this.sets = Collections.unmodifiableList(sets);
		this.features = features;
		this.files = files;
		this.totalBytes = totalBytes;
		this.localBytes = localBytes;
		this.problems = Collections.unmodifiableList(problems);
	}

	/** "mpq" or "casc". */
	public String getKind() {
		return this.kind;
	}

	/** "1.30.4.11274", or "unknown". */
	public String getGameVersion() {
		return this.gameVersion;
	}

	/** The last part of the version ("11274"), or null. */
	public String getSourceBuild() {
		return "unknown".equals(this.gameVersion) ? null : PackageManifest.buildOf(this.gameVersion);
	}

	/** The CASC build key, which changes with every game update; null for an old game. */
	public String getBuildKey() {
		return this.buildKey;
	}

	/** The CASC branch ("eu", "us"), or null. */
	public String getBranch() {
		return this.branch;
	}

	/** The language the game shows its texts in ("enUS"), or null when the game does not say. */
	public String getLocale() {
		return this.locale;
	}

	/** Every language whose files are fully on this device. */
	public List<String> getLocales() {
		return this.locales;
	}

	/** "roc" or "roc+tft". */
	public String getEdition() {
		return this.edition;
	}

	public List<GraphicsSetInfo> getSets() {
		return this.sets;
	}

	/** The set names, comma separated: "sd", "sd,hd,de". */
	public String getSetNames() {
		final StringBuilder names = new StringBuilder();
		for (final GraphicsSetInfo set : this.sets) {
			names.append(names.length() == 0 ? "" : ",").append(set.getName());
		}
		return names.toString();
	}

	/** As in the package manifest: "reforgedUI,achievements,reforgedCampaign,movies", or "". */
	public String getFeatures() {
		return this.features;
	}

	public int getFiles() {
		return this.files;
	}

	/** Every game file's size, downloaded or not. */
	public long getTotalBytes() {
		return this.totalBytes;
	}

	/** What is on this device. */
	public long getLocalBytes() {
		return this.localBytes;
	}

	public List<Problem> getProblems() {
		return this.problems;
	}

	/** True when a problem stops the game from being used. */
	public boolean isBlocked() {
		for (final Problem problem : this.problems) {
			if (problem.isBlocking()) {
				return true;
			}
		}
		return false;
	}
}
