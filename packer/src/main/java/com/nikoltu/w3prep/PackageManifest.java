package com.nikoltu.w3prep;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * The package's manifest, format 2: "w3-package-files.txt" lists every file with its size and CRC, and
 * "w3-package.txt" describes the package (format, packer, rules, source, version, language, features) and ends with
 * the CRC of the file list. Both are written after the game files and before the old marker, which stays last for
 * engines that know only the marker. The planner puts both in the plan with their final names; their contents are
 * made by the writer, because the CRCs are known only once the files are written.
 */
public final class PackageManifest {
	public static final String FILE_LIST = "w3-package-files.txt";
	public static final String MANIFEST = "w3-package.txt";
	public static final int FORMAT = 2;
	/**
	 * The version of each stage that shapes a Classic package. A stage's number goes up when the packer would now
	 * write different files from the same source, so an app update can tell which packages to redo.
	 */
	public static final String RULES = "classic=1";

	private PackageManifest() {
	}

	public static boolean isGenerated(final String zipPath) {
		final String name = zipPath.substring(zipPath.lastIndexOf('/') + 1);
		return FILE_LIST.equals(name) || MANIFEST.equals(name);
	}

	static boolean isFileList(final String zipPath) {
		return zipPath.endsWith(FILE_LIST);
	}

	/** The fields the planner knows; the writer adds the checksum. */
	static byte[] template(final Map<String, String> fields) {
		final StringBuilder text = new StringBuilder();
		for (final Map.Entry<String, String> field : fields.entrySet()) {
			if ((field.getValue() != null) && !field.getValue().isEmpty()) {
				text.append(field.getKey()).append('=').append(field.getValue()).append('\n');
			}
		}
		return text.toString().getBytes(StandardCharsets.UTF_8);
	}

	static Map<String, String> fields(final String gameVersion, final String source, final String locale,
			final String profile, final List<PlanEntry> entries, final int entryCount) {
		final Map<String, String> fields = new LinkedHashMap<>();
		fields.put("format", Integer.toString(FORMAT));
		fields.put("packer", PackerInfo.NAME + " " + PackerInfo.version());
		fields.put("tool", PackerInfo.tool());
		fields.put("rules", RULES);
		fields.put("source", source);
		final boolean known = (gameVersion != null) && !gameVersion.isEmpty() && !"unknown".equals(gameVersion);
		fields.put("gameVersion", known ? gameVersion : null);
		fields.put("sourceBuild", known ? buildOf(gameVersion) : null);
		fields.put("edition", edition(entries));
		fields.put("locale", locale);
		fields.put("features", features(entries));
		fields.put("profile", profile);
		fields.put("entries", Integer.toString(entryCount));
		return fields;
	}

	/** The build, the last part of "1.27.1.7085" or "3.0.1.24371". */
	static String buildOf(final String gameVersion) {
		final String[] parts = gameVersion.split("\\.");
		return (parts.length >= 4) && parts[parts.length - 1].matches("\\d+") ? parts[parts.length - 1] : null;
	}

	/**
	 * "roc+tft" when the Frozen Throne's game files are there ("custom_v1/" in an old game, "_balance/custom_v1.w3mod/"
	 * from Reforged), else "roc".
	 */
	static String edition(final List<PlanEntry> entries) {
		for (final PlanEntry entry : entries) {
			final String path = entry.getZipPath();
			if (path.startsWith("custom_v1/") || path.startsWith("melee_v1/")
					|| path.startsWith("_balance/custom_v1.w3mod/")) {
				return "roc+tft";
			}
		}
		return "roc";
	}

	/** What the engine would otherwise find out by looking for files. */
	static String features(final List<PlanEntry> entries) {
		boolean reforgedUi = false;
		boolean achievements = false;
		boolean reforgedCampaign = false;
		boolean movies = false;
		for (final PlanEntry entry : entries) {
			final String path = entry.getZipPath();
			reforgedUi |= path.startsWith("webui/");
			achievements |= "achievement/achievements.json".equals(path);
			reforgedCampaign |= "ui/campaigninforeforged.txt".equals(path);
			movies |= path.startsWith("movies/");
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

	/** The file list over what was written before it: "path size crc32", sorted by path. */
	static byte[] fileList(final List<WrittenFile> written) {
		final List<WrittenFile> files = new ArrayList<>();
		for (final WrittenFile file : written) {
			if (!isGenerated(file.getZipPath()) && !isMarker(file.getZipPath())) {
				files.add(file);
			}
		}
		files.sort((a, b) -> a.getZipPath().compareTo(b.getZipPath()));
		final StringBuilder text = new StringBuilder();
		for (final WrittenFile file : files) {
			text.append(file.getZipPath()).append(' ').append(file.getSize()).append(' ')
					.append(String.format("%08x", file.getCrc())).append('\n');
		}
		return text.toString().getBytes(StandardCharsets.UTF_8);
	}

	static byte[] manifest(final byte[] template, final byte[] fileList) {
		final CRC32 crc = new CRC32();
		crc.update(fileList);
		final byte[] checksum = String.format("checksum=crc32:%08x%n", crc.getValue()).replace("\r", "")
				.getBytes(StandardCharsets.UTF_8);
		final byte[] text = new byte[template.length + checksum.length];
		System.arraycopy(template, 0, text, 0, template.length);
		System.arraycopy(checksum, 0, text, template.length, checksum.length);
		return text;
	}

	static boolean isMarker(final String zipPath) {
		final String name = zipPath.substring(zipPath.lastIndexOf('/') + 1);
		return name.startsWith("w3-datapacker");
	}

	/** The content of a generated entry, made from the files written before it. */
	static byte[] contentOf(final PlanEntry entry, final List<WrittenFile> writtenBefore) {
		final byte[] list = fileList(writtenBefore);
		return isFileList(entry.getZipPath()) ? list : manifest(entry.getInlineContent(), list);
	}
}
