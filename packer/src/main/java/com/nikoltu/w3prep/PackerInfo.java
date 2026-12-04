package com.nikoltu.w3prep;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * The library's own version and the name of the tool that writes a package, which goes into the package's marker.
 * A front end names itself with a "/w3packer/tool.properties" resource ("tool=Reforged Extractor toolkit 0.6.0") or
 * with {@link #setTool}; without either, the library names itself.
 */
public final class PackerInfo {
	public static final String NAME = "w3-packer";
	private static String version;
	private static String resourceTool;
	private static volatile String tool;

	private PackerInfo() {
	}

	public static synchronized String version() {
		if (version == null) {
			version = property("/w3packer/version.properties", "version", "dev");
			resourceTool = property("/w3packer/tool.properties", "tool", null);
		}
		return version;
	}

	/** "Reforged Extractor toolkit 0.6.0", or "w3-packer 0.1.0" when no front end named itself. */
	public static String tool() {
		final String own = version();
		if (tool != null) {
			return tool;
		}
		return resourceTool != null ? resourceTool : NAME + " " + own;
	}

	public static void setTool(final String nameAndVersion) {
		tool = nameAndVersion;
	}

	private static String property(final String resource, final String key, final String fallback) {
		try (InputStream in = PackerInfo.class.getResourceAsStream(resource)) {
			if (in == null) {
				return fallback;
			}
			final Properties properties = new Properties();
			properties.load(in);
			final String value = properties.getProperty(key, fallback);
			return (value == null) || value.contains("${") ? fallback : value;
		} catch (final IOException e) {
			return fallback;
		}
	}
}
