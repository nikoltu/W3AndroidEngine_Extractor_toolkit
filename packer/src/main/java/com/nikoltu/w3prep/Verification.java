package com.nikoltu.w3prep;

import java.util.Collections;
import java.util.List;

/** The result of {@link W3Packer#verify}: how many files were read and what was wrong with them. */
public final class Verification {
	public enum Level {
		/** The index only: the required files are listed and on the device. Under a second. */
		QUICK,
		/** QUICK, then the required files and a spread sample read with their hashes. A few seconds. */
		SAMPLE,
		/** Every file on the device read with its hash. Minutes; for a repair check, not for an import. */
		FULL
	}

	private final Level level;
	private final int checked;
	private final int mismatched;
	private final int unreadable;
	private final List<SourceInfo.Problem> problems;

	Verification(final Level level, final int checked, final int mismatched, final int unreadable,
			final List<SourceInfo.Problem> problems) {
		this.level = level;
		this.checked = checked;
		this.mismatched = mismatched;
		this.unreadable = unreadable;
		this.problems = Collections.unmodifiableList(problems);
	}

	public Level getLevel() {
		return this.level;
	}

	/** Files read with their hashes. */
	public int getChecked() {
		return this.checked;
	}

	public int getMismatched() {
		return this.mismatched;
	}

	public int getUnreadable() {
		return this.unreadable;
	}

	/** The describe problems that still hold, and what the reads found. */
	public List<SourceInfo.Problem> getProblems() {
		return this.problems;
	}

	public boolean isBlocked() {
		for (final SourceInfo.Problem problem : this.problems) {
			if (problem.isBlocking()) {
				return true;
			}
		}
		return false;
	}
}
