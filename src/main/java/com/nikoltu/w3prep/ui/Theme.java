package com.nikoltu.w3prep.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.swing.UIManager;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;

/** The colours of the Android launcher's game data screen, so the PC tool looks like the same product. */
public final class Theme {
	public static final Color SKY_TOP = new Color(0x121A3A);
	public static final Color SKY_MIDDLE = new Color(0x070A18);
	public static final Color SKY_EDGE = new Color(0x030409);
	public static final Color GROUND = SKY_MIDDLE;
	public static final Color PANEL = new Color(0x05060C);
	public static final Color PANEL_2 = new Color(0x0A0B10);
	public static final Color BRONZE = new Color(0x73590A);
	public static final Color BRONZE_INNER = new Color(0x46412D);
	public static final Color EDGE = BRONZE_INNER;
	public static final Color RULE = new Color(0x2C2B27);
	public static final Color FIELD_EDGE = BRONZE_INNER;
	public static final Color TEXT = new Color(0xECE3CF);
	public static final Color SOFT = new Color(0xD3C9B3);
	public static final Color MUTED = new Color(0xA9A190);
	public static final Color DIM = new Color(0x5C5A52);
	public static final Color GOLD = new Color(0xE8C76A);
	public static final Color GOLD_HI = new Color(0xF4DA8E);
	public static final Color GOLD_WASH = new Color(0x15120A);
	public static final Color ON_GOLD = new Color(0x14110A);
	public static final Color BLUE_TOP = new Color(0x14239A);
	public static final Color BLUE_BOTTOM = new Color(0x000039);
	public static final Color BLUE_EDGE = new Color(0x2B3FBF);
	public static final Color OK = new Color(0x8FD49E);
	public static final Color OK_BG = new Color(0x102416);
	public static final Color OK_EDGE = new Color(0x2F5A3A);
	public static final Color WARN = GOLD;
	public static final Color WARN_BG = new Color(0x1E1A0C);
	public static final Color ERR = new Color(0xE29A9A);
	public static final Color ERR_BG = new Color(0x240E0C);
	public static final Color ERR_EDGE = new Color(0x8A1E14);

	private static Font body;
	private static Font mono;
	private static String serif;

	private Theme() {
	}

	public static void install() {
		final Map<String, String> extra = new HashMap<>();
		extra.put("@accentColor", "#E8C76A");
		extra.put("@background", "#070A18");
		extra.put("@foreground", "#ECE3CF");
		FlatLaf.setGlobalExtraDefaults(extra);
		FlatDarkLaf.setup();

		final Font base = UIManager.getFont("defaultFont");
		body = base.deriveFont(13f);
		UIManager.put("defaultFont", body);
		mono = pickMono(12f);
		serif = pickSerif();

		UIManager.put("Panel.background", GROUND);
		UIManager.put("RootPane.background", GROUND);
		UIManager.put("TitlePane.background", PANEL);
		UIManager.put("TitlePane.inactiveBackground", PANEL);
		UIManager.put("TitlePane.foreground", GOLD);
		UIManager.put("Label.foreground", TEXT);
		UIManager.put("Component.arc", 0);
		UIManager.put("Button.arc", 0);
		UIManager.put("CheckBox.arc", 0);
		UIManager.put("ProgressBar.arc", 0);
		UIManager.put("TextComponent.arc", 0);
		UIManager.put("Component.borderColor", FIELD_EDGE);
		UIManager.put("Component.focusedBorderColor", GOLD);
		UIManager.put("Component.focusColor", new Color(0x66E8C76A, true));
		UIManager.put("Button.background", PANEL);
		UIManager.put("Button.foreground", GOLD);
		UIManager.put("Button.borderColor", BRONZE);
		UIManager.put("Button.default.foreground", GOLD);
		UIManager.put("Button.default.focusedForeground", GOLD);
		UIManager.put("Button.default.hoverForeground", GOLD_HI);
		UIManager.put("TextField.background", PANEL);
		UIManager.put("TextField.inactiveBackground", PANEL);
		UIManager.put("TextField.foreground", TEXT);
		UIManager.put("TextField.inactiveForeground", TEXT);
		UIManager.put("ProgressBar.foreground", GOLD);
		UIManager.put("ProgressBar.background", PANEL);
		UIManager.put("ScrollPane.background", GROUND);
		UIManager.put("ScrollBar.track", PANEL);
		UIManager.put("ScrollBar.thumb", BRONZE_INNER);
		UIManager.put("ScrollBar.width", 10);
		UIManager.put("CheckBox.foreground", TEXT);
		UIManager.put("RadioButton.foreground", TEXT);
		UIManager.put("CheckBox.icon.background", PANEL);
		UIManager.put("CheckBox.icon.borderColor", BRONZE);
		UIManager.put("CheckBox.icon.selectedBackground", PANEL);
		UIManager.put("CheckBox.icon.selectedBorderColor", GOLD);
		UIManager.put("CheckBox.icon.checkmarkColor", GOLD);
		UIManager.put("CheckBox.icon.hoverBorderColor", GOLD);
		UIManager.put("CheckBox.icon.focusedBorderColor", GOLD);
		UIManager.put("CheckBox.icon.disabledBackground", PANEL_2);
		UIManager.put("CheckBox.icon.disabledBorderColor", RULE);
		UIManager.put("ToolTip.background", PANEL);
		UIManager.put("ToolTip.foreground", TEXT);
	}

	private static Font pickMono(final float size) {
		final List<String> families = Arrays
				.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
		for (final String name : Arrays.asList("Cascadia Mono", "Consolas", "SF Mono", "Menlo", "DejaVu Sans Mono", "Liberation Mono")) {
			if (families.contains(name)) {
				return new Font(name, Font.PLAIN, Math.round(size));
			}
		}
		return new Font(Font.MONOSPACED, Font.PLAIN, Math.round(size));
	}

	/** The launcher writes its titles and buttons in a bold serif; the game's own font is not ours to ship. */
	private static String pickSerif() {
		final List<String> families = Arrays
				.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
		for (final String name : Arrays.asList("Georgia", "Palatino Linotype", "Book Antiqua", "Palatino",
				"DejaVu Serif", "Liberation Serif")) {
			if (families.contains(name)) {
				return name;
			}
		}
		return Font.SERIF;
	}

	public static Font body(final float size) {
		return body.deriveFont(size);
	}

	public static Font bold(final float size) {
		return body.deriveFont(Font.BOLD, size);
	}

	/** Titles and buttons, as in the launcher. */
	public static Font serif(final float size) {
		return new Font(serif == null ? Font.SERIF : serif, Font.BOLD, Math.round(size)).deriveFont(size);
	}

	public static Font mono() {
		return mono;
	}
}
