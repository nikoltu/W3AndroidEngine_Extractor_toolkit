package com.nikoltu.w3prep;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.nikoltu.w3packer.hiveworkshop.blizzard.casc.info.Info;
import com.nikoltu.w3packer.hiveworkshop.blizzard.casc.nio.HashMismatchException;

/**
 * Describes and checks a game without converting it, and keeps the pointer manifest that lets the engine read a CASC
 * game in place. Two CASC layouts are known: Reforged ("war3.w3mod\_hd.w3mod\…", "war3.w3mod\_locales\enus.w3mod\…")
 * and 1.30/1.31, which keeps the old archives as folders ("war3.mpq\…", "enus-war3local.mpq\…").
 */
final class SourceCheck {
	static final String KIND_POINTER = "pointer";
	private static final List<String> REQUIRED = Arrays.asList("units\\unitdata.slk", "scripts\\common.j",
			"scripts\\blizzard.j");
	private static final int SAMPLE_CLASSIC = 20;
	private static final int SAMPLE_OTHER = 5;
	private static final Pattern TEXT_LOCALE = Pattern.compile("([a-zA-Z]{4}) text\\?");
	private static final Pattern REFORGED_LOCALE = Pattern.compile("war3\\.w3mod\\\\_locales\\\\([a-z]{4})\\.w3mod\\\\.*");
	private static final Pattern ARCHIVE_LOCALE = Pattern.compile("([a-z]{4})-war3local\\.mpq\\\\.*");

	/** Every file of the game sorted into Classic ("sd"), a Reforged set or a language. */
	static final class Layout {
		final Map<String, List<StorageEntry>> sets = new LinkedHashMap<>();
		final Map<String, List<StorageEntry>> locales = new TreeMap<>();
		/** Where the Classic files' paths start, per root ("war3.w3mod\", "war3.mpq\"). */
		final List<String> classicRoots = new ArrayList<>();

		List<StorageEntry> set(final String name) {
			return this.sets.computeIfAbsent(name, k -> new ArrayList<>());
		}
	}

	private SourceCheck() {
	}

	static Layout layout(final List<StorageEntry> entries) {
		final Layout layout = new Layout();
		layout.set("sd");
		for (final StorageEntry entry : entries) {
			final String path = entry.getPath().toLowerCase(Locale.ROOT);
			Matcher locale;
			if (path.startsWith("war3.w3mod\\")) {
				if (!layout.classicRoots.contains("war3.w3mod\\")) {
					layout.classicRoots.add("war3.w3mod\\");
				}
				if ((locale = REFORGED_LOCALE.matcher(path)).matches()) {
					layout.locales.computeIfAbsent(locale.group(1), k -> new ArrayList<>()).add(entry);
				} else if (path.startsWith("war3.w3mod\\_hd.w3mod\\")) {
					layout.set("hd").add(entry);
				} else if (path.startsWith("war3.w3mod\\_de.w3mod\\")) {
					layout.set("de").add(entry);
				} else {
					layout.set("sd").add(entry);
				}
			} else if ((locale = ARCHIVE_LOCALE.matcher(path)).matches()) {
				layout.locales.computeIfAbsent(locale.group(1), k -> new ArrayList<>()).add(entry);
			} else if (path.matches("[a-z0-9_]+\\.mpq\\\\.*")) {
				final String root = path.substring(0, path.indexOf('\\') + 1);
				if ("war3.mpq\\".equals(root) && !layout.classicRoots.contains(root)) {
					layout.classicRoots.add(root);
				}
				layout.set("sd").add(entry);
			}
			// anything else (the game's programs, its browser) is not game data
		}
		return layout;
	}

	static String localeName(final String lowerCase) {
		return lowerCase.substring(0, 2) + lowerCase.substring(2).toUpperCase(Locale.ROOT);
	}

	static SourceInfo describe(final GameStorage storage) throws IOException {
		final List<StorageEntry> entries = storage.listEntries();
		final Layout layout = layout(entries);
		final List<SourceInfo.Problem> problems = new ArrayList<>();
		final boolean casc = storage instanceof CascGameStorage;

		final List<SourceInfo.GraphicsSetInfo> sets = new ArrayList<>();
		int files = 0;
		long total = 0;
		long local = 0;
		for (final Map.Entry<String, List<StorageEntry>> set : layout.sets.entrySet()) {
			final long[] sizes = sizes(set.getValue());
			if (set.getValue().isEmpty()) {
				continue;
			}
			sets.add(new SourceInfo.GraphicsSetInfo(set.getKey(), set.getValue().size(), sizes[0], sizes[1]));
			files += set.getValue().size();
			total += sizes[0];
			local += sizes[1];
			final int missing = (int) set.getValue().stream().filter(e -> !e.isLocal()).count();
			if (missing > 0) {
				final boolean classic = "sd".equals(set.getKey());
				problems.add(new SourceInfo.Problem(SourceInfo.Problem.Code.NOT_DOWNLOADED, classic, missing,
						missing + " files of the " + set.getKey().toUpperCase(Locale.ROOT)
								+ " graphics are not downloaded yet. Let the game launcher finish."));
			}
		}

		final List<String> completeLocales = new ArrayList<>();
		for (final Map.Entry<String, List<StorageEntry>> locale : layout.locales.entrySet()) {
			final long[] sizes = sizes(locale.getValue());
			files += locale.getValue().size();
			total += sizes[0];
			local += sizes[1];
			if (sizes[1] >= sizes[0]) {
				completeLocales.add(localeName(locale.getKey()));
			}
		}

		String locale = storage.getLocale();
		String buildKey = null;
		String branch = null;
		if (casc) {
			final CascGameStorage cascStorage = (CascGameStorage) storage;
			buildKey = cascStorage.buildInfoField("Build Key");
			branch = cascStorage.buildInfoField("Branch");
			final String tags = cascStorage.buildInfoField("Tags");
			final Matcher text = TEXT_LOCALE.matcher(tags == null ? "" : tags);
			if (text.find()) {
				locale = localeName(text.group(1).toLowerCase(Locale.ROOT));
			} else if (completeLocales.size() == 1) {
				locale = completeLocales.get(0);
			}
			if (buildKey == null) {
				problems.add(new SourceInfo.Problem(SourceInfo.Problem.Code.INACTIVE_BUILD, false, 0,
						"The game names no active build. Start the game launcher once to repair it."));
			}
			if ((locale != null) && layout.locales.containsKey(locale.toLowerCase(Locale.ROOT))) {
				final int missing = (int) layout.locales.get(locale.toLowerCase(Locale.ROOT)).stream()
						.filter(e -> !e.isLocal()).count();
				if (missing > 0) {
					problems.add(new SourceInfo.Problem(SourceInfo.Problem.Code.NOT_DOWNLOADED, true, missing,
							missing + " files of the " + locale + " language are not downloaded yet. Let the game "
									+ "launcher finish."));
				}
			}
		} else if (locale != null) {
			completeLocales.add(locale);
		}

		if (layout.classicRoots.isEmpty()) {
			problems.add(new SourceInfo.Problem(SourceInfo.Problem.Code.UNSUPPORTED_VERSION, true, 0,
					"This game version keeps its files in a way this launcher does not know yet."));
		} else {
			final int missing = requiredPaths(layout, entries).size() < REQUIRED.size()
					? REQUIRED.size() - requiredPaths(layout, entries).size()
					: 0;
			if (missing > 0) {
				problems.add(new SourceInfo.Problem(SourceInfo.Problem.Code.REQUIRED_MISSING, true, missing,
						"Files the game cannot run without are missing. Repair the game in its launcher."));
			}
		}
		final int unreadableNames = storage.getUnreadableNames().size();
		if (unreadableNames > 0) {
			problems.add(new SourceInfo.Problem(SourceInfo.Problem.Code.UNREADABLE_NAMES, false, unreadableNames,
					unreadableNames + " file names could not be read; those files are left out."));
		}

		final String edition = casc || ((storage instanceof MpqGameStorage)
				&& ((MpqGameStorage) storage).getInstall().hasFrozenThrone()) ? "roc+tft" : "roc";
		if ((storage instanceof MpqGameStorage) && "roc".equals(edition)) {
			problems.add(new SourceInfo.Problem(SourceInfo.Problem.Code.TFT_REQUIRED, true, 0,
					"This game has Reign of Chaos only. Install The Frozen Throne and pick the folder again."));
		}
		return new SourceInfo(casc ? "casc" : (storage.getSource() != null ? storage.getSource() : "casc"),
				storage.getVersion(), buildKey, branch, locale, completeLocales, edition, sets,
				features(layout.set("sd")), files, total, local, problems);
	}

	private static long[] sizes(final List<StorageEntry> entries) {
		long total = 0;
		long local = 0;
		for (final StorageEntry entry : entries) {
			total += entry.getSize();
			if (entry.isLocal()) {
				local += entry.getSize();
			}
		}
		return new long[] { total, local };
	}

	/** The required files that are listed and on the device, by their storage paths. */
	static List<String> requiredPaths(final Layout layout, final List<StorageEntry> entries) {
		final Map<String, StorageEntry> byPath = new LinkedHashMap<>();
		for (final StorageEntry entry : entries) {
			byPath.put(entry.getPath().toLowerCase(Locale.ROOT), entry);
		}
		final List<String> found = new ArrayList<>();
		for (final String required : REQUIRED) {
			for (final String root : layout.classicRoots) {
				final StorageEntry entry = byPath.get(root + required);
				if ((entry != null) && entry.isLocal()) {
					found.add(entry.getPath());
					break;
				}
			}
		}
		return found;
	}

	static String features(final List<StorageEntry> classic) {
		boolean reforgedUi = false;
		boolean achievements = false;
		boolean reforgedCampaign = false;
		boolean movies = false;
		for (final StorageEntry entry : classic) {
			final String path = entry.getPath().toLowerCase(Locale.ROOT);
			final String rest = path.substring(path.indexOf('\\') + 1);
			reforgedUi |= rest.startsWith("webui\\");
			achievements |= "achievement\\achievements.json".equals(rest);
			reforgedCampaign |= "ui\\campaigninforeforged.txt".equals(rest);
			movies |= rest.startsWith("movies\\");
		}
		final List<String> features = new ArrayList<>();
		if (reforgedUi) {
			features.add("reforgedUI");
		}
		if (achievements) {
			features.add("achievements");
		}
		if (reforgedCampaign) {
			features.add("reforgedCampaign");
		}
		if (movies) {
			features.add("movies");
		}
		return String.join(",", features);
	}

	static Verification verify(final GameStorage storage, final Verification.Level level, final Progress progress)
			throws IOException, PackCancelledException {
		return verify(storage, describe(storage), level, progress);
	}

	static Verification verify(final GameStorage storage, final SourceInfo info, final Verification.Level level,
			final Progress progress) throws IOException, PackCancelledException {
		final List<SourceInfo.Problem> problems = new ArrayList<>(info.getProblems());
		if (level == Verification.Level.QUICK) {
			return new Verification(level, 0, 0, 0, problems);
		}
		final List<StorageEntry> entries = storage.listEntries();
		final Layout layout = layout(entries);
		final List<String> toRead = new ArrayList<>(requiredPaths(layout, entries));
		final List<List<StorageEntry>> groups = new ArrayList<>(layout.sets.values());
		if ((info.getLocale() != null) && layout.locales.containsKey(info.getLocale().toLowerCase(Locale.ROOT))) {
			groups.add(layout.locales.get(info.getLocale().toLowerCase(Locale.ROOT)));
		}
		for (int i = 0; i < groups.size(); i++) {
			final List<StorageEntry> local = new ArrayList<>();
			for (final StorageEntry entry : groups.get(i)) {
				if (entry.isLocal()) {
					local.add(entry);
				}
			}
			if (level == Verification.Level.FULL) {
				for (final StorageEntry entry : local) {
					toRead.add(entry.getPath());
				}
			} else {
				final int count = Math.min(local.size(), i == 0 ? SAMPLE_CLASSIC : SAMPLE_OTHER);
				for (int k = 0; k < count; k++) {
					toRead.add(local.get((int) (((long) k * local.size()) / count)).getPath());
				}
			}
		}

		final Map<String, Long> sizes = new LinkedHashMap<>();
		for (final StorageEntry entry : entries) {
			sizes.put(entry.getPath(), entry.getSize());
		}
		int checked = 0;
		int mismatched = 0;
		int unreadable = 0;
		progress.setPhase(Progress.Phase.VERIFY);
		for (final String path : new java.util.LinkedHashSet<>(toRead)) {
			progress.checkCancelled();
			progress.setCurrentFile(path);
			try {
				storage.read(path);
				checked++;
			} catch (final HashMismatchException e) {
				mismatched++;
			} catch (final IOException | RuntimeException e) {
				unreadable++;
			}
			progress.fileCopied(sizes.getOrDefault(path, 0L));
		}
		if (mismatched > 0) {
			problems.add(new SourceInfo.Problem(SourceInfo.Problem.Code.HASH_MISMATCH, true, mismatched,
					mismatched + " files are damaged. Repair the game in its launcher (Scan and Repair)."));
		}
		if (unreadable > 0) {
			problems.add(new SourceInfo.Problem(SourceInfo.Problem.Code.UNREADABLE_FILES, true, unreadable,
					unreadable + " files could not be read. Repair the game in its launcher (Scan and Repair)."));
		}
		progress.setPhase(Progress.Phase.DONE);
		return new Verification(level, checked + mismatched, mismatched, unreadable, problems);
	}

	/** The fields of a pointer manifest, in their order. */
	static Map<String, String> pointerFields(final SourceInfo info, final Verification verification,
			final Path location) {
		final Map<String, String> fields = new LinkedHashMap<>();
		fields.put("format", Integer.toString(PackageManifest.FORMAT));
		fields.put("kind", KIND_POINTER);
		fields.put("packer", PackerInfo.NAME + " " + PackerInfo.version());
		fields.put("tool", PackerInfo.tool());
		fields.put("rules", PackageManifest.RULES);
		fields.put("source", info.getKind());
		fields.put("location", location.toAbsolutePath().normalize().toString());
		fields.put("buildKey", info.getBuildKey());
		fields.put("branch", info.getBranch());
		fields.put("gameVersion", "unknown".equals(info.getGameVersion()) ? null : info.getGameVersion());
		fields.put("sourceBuild", info.getSourceBuild());
		fields.put("edition", info.getEdition());
		fields.put("locale", info.getLocale());
		fields.put("locales", String.join(",", info.getLocales()));
		fields.put("sets", info.getSetNames());
		fields.put("features", info.getFeatures());
		fields.put("verified", verification == null ? null : verification.getLevel().name().toLowerCase(Locale.ROOT));
		final List<String> problems = new ArrayList<>();
		for (final SourceInfo.Problem problem : verification == null ? info.getProblems()
				: verification.getProblems()) {
			problems.add(problem.toString());
		}
		fields.put("problems", String.join(",", problems));
		return fields;
	}

	static void writePointer(final SourceInfo info, final Verification verification, final Path location,
			final Path target) throws IOException {
		Files.createDirectories(target);
		final Path manifest = target.resolve(PackageManifest.MANIFEST);
		final Path part = target.resolve(PackageManifest.MANIFEST + ".part");
		Files.write(part, PackageManifest.template(pointerFields(info, verification, location)));
		Files.move(part, manifest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	static Map<String, String> readManifest(final Path manifest) throws IOException {
		final Map<String, String> fields = new LinkedHashMap<>();
		for (final String line : new String(Files.readAllBytes(manifest), StandardCharsets.UTF_8).split("\n")) {
			final int equals = line.indexOf('=');
			if (equals > 0) {
				fields.put(line.substring(0, equals), line.substring(equals + 1).trim());
			}
		}
		return fields;
	}

	static W3Packer.PointerState checkPointer(final Path target) {
		final Map<String, String> fields;
		try {
			fields = readManifest(target.resolve(PackageManifest.MANIFEST));
		} catch (final IOException e) {
			return W3Packer.PointerState.BROKEN;
		}
		final String location = fields.get("location");
		if (!KIND_POINTER.equals(fields.get("kind")) || (location == null) || location.isEmpty()) {
			return W3Packer.PointerState.BROKEN;
		}
		final Path buildInfo = java.nio.file.Paths.get(location).resolve(Info.BUILD_INFO_FILE_NAME);
		final String now;
		try {
			if (!Files.isRegularFile(buildInfo)) {
				return W3Packer.PointerState.MOVED;
			}
			now = activeField(new Info(ByteBuffer.wrap(Files.readAllBytes(buildInfo))), "Build Key");
		} catch (final IOException | RuntimeException e) {
			return W3Packer.PointerState.MOVED;
		}
		final String then = fields.get("buildKey");
		return (then == null) || then.isEmpty() || then.equals(now) ? W3Packer.PointerState.OK
				: W3Packer.PointerState.UPDATED;
	}

	/** The field of the active record of a .build.info, or null. */
	static String activeField(final Info info, final String name) {
		final int active = info.getFieldIndex("Active");
		final int field = info.getFieldIndex(name);
		if (field == -1) {
			return null;
		}
		for (int record = 0; record < info.getRecordCount(); record++) {
			if ((active == -1) || "1".equals(info.getField(record, active))) {
				final String value = info.getField(record, field);
				return (value == null) || value.isEmpty() ? null : value;
			}
		}
		return null;
	}
}
