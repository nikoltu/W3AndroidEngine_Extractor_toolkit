package com.nikoltu.w3prep.ui;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.nio.file.Path;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ScrollPaneConstants;

import com.nikoltu.w3prep.Platform;

final class ReadyScreen extends JPanel {
	private static final long serialVersionUID = 1L;
	static final String LEGAL = "For use with your own legal copy only. Do not share the prepared files. "
			+ "This tool only reads your game install and never connects to the internet.";

	/** What the run makes: a Classic ZIP, or a copy of the game's storage for Reforged and DE graphics. */
	enum Choice {
		CLASSIC, REFORGED
	}

	final JButton helpButton = Ui.quiet("Help");
	final JButton logButton = Ui.quiet("Log folder");
	final JButton chooseInstallButton = Ui.button("Choose…");
	final JButton changeOutputButton = Ui.button("Change…");
	final JButton createButton = Ui.primary("Prepare game files");

	private final JLabel title = Ui.title("Prepare game files");
	private final WrapText subtitle = Ui.sub("");
	private final RoundPanel installCard = Ui.card();
	private final JTextField installField = Ui.pathField("Game install folder");
	private final JPanel installStatus = Ui.column(8);
	private final RoundPanel prepareCard = Ui.card();
	private final JTextField outputField = Ui.pathField("Save to");
	private final WrapText summary = Ui.text("", Theme.SOFT);
	private final JPanel packageError = Ui.column(0);
	private final JPanel prepareBody = Ui.column(12);
	private final WrapText preparePlaceholder = Ui.text("Shown after a game install is found.", Theme.DIM);

	private final JRadioButton classic = new JRadioButton("Classic", true);
	private final JRadioButton reforged = new JRadioButton("Reforged / DE");
	private final JCheckBox cinematics = new JCheckBox("Cinematics");
	private final OptionRow classicRow;
	private final OptionRow reforgedRow;
	private Path outputFolder;

	ReadyScreen() {
		super(new BorderLayout());
		setOpaque(false);

		final JPanel header = new JPanel(new BorderLayout(16, 0));
		header.setOpaque(false);
		final JPanel titles = Ui.column(4);
		titles.add(this.title);
		titles.add(this.subtitle);
		header.add(titles, BorderLayout.CENTER);
		header.add(Ui.row(2, this.helpButton, this.logButton), BorderLayout.EAST);

		this.installCard.add(Ui.heading("Game install folder"));
		this.installCard.add(Ui.fieldRow(this.installField, this.chooseInstallButton));
		this.installCard.add(this.installStatus);

		final ButtonGroup choices = new ButtonGroup();
		choices.add(this.classic);
		choices.add(this.reforged);
		this.classicRow = new OptionRow(this.classic,
				"The original Warcraft III files in one ZIP. In the launcher: Import file.", true);
		this.reforgedRow = new OptionRow(this.reforged, "", true);
		final JPanel tiles = new JPanel(new GridLayout(1, 2, 12, 0));
		tiles.setOpaque(false);
		tiles.add(this.classicRow);
		tiles.add(this.reforgedRow);
		this.cinematics.setFont(Theme.bold(13f));
		this.cinematics.setOpaque(false);

		this.prepareBody.add(tiles);
		this.prepareBody.add(Ui.row(0, this.cinematics));
		this.prepareBody.add(Ui.heading("Save to"));
		this.prepareBody.add(Ui.fieldRow(this.outputField, this.changeOutputButton));
		this.prepareBody.add(this.summary);
		this.prepareBody.add(this.packageError);
		this.prepareCard.add(Ui.heading("Prepare game files"));
		this.prepareCard.add(this.prepareBody);
		this.prepareCard.add(this.preparePlaceholder);

		final JPanel body = new ScrollColumn(16);
		body.setBorder(BorderFactory.createEmptyBorder(22, 32, 12, 32));
		body.add(header);
		body.add(this.installCard);
		body.add(this.prepareCard);
		final JScrollPane scroll = new JScrollPane(body, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
				ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.setOpaque(false);
		scroll.getViewport().setOpaque(false);
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		add(scroll, BorderLayout.CENTER);

		final JPanel footer = Ui.column(12);
		footer.setBorder(BorderFactory.createEmptyBorder(8, 32, 18, 32));
		final JPanel buttonRow = new JPanel(new BorderLayout());
		buttonRow.setOpaque(false);
		buttonRow.add(this.createButton, BorderLayout.EAST);
		footer.add(buttonRow);
		footer.add(Ui.rule());
		footer.add(new WrapText(LEGAL, Theme.body(12f), Theme.MUTED));
		add(footer, BorderLayout.SOUTH);

		this.classic.addItemListener(e -> refreshChoice());
		setReforgedAvailable(false, "");
		showChecking(null);
	}

	void showChecking(final Path folder) {
		this.subtitle.setText("Looking for your game install…");
		this.installField.setText(folder == null ? "" : folder.toString());
		this.installStatus.removeAll();
		this.installStatus.add(Ui.flowOf(Ui.chip("Checking…", Ui.ChipKind.IDLE)));
		this.installCard.setColors(Theme.PANEL, Theme.BRONZE);
		setPrepareAvailable(false);
		this.createButton.setEnabled(false);
		refresh();
	}

	void showFound(final Path install, final String version, final String language, final String kind) {
		this.subtitle.setText("Your game install was found. Nothing in it will be changed.");
		this.installField.setText(install.toString());
		this.installStatus.removeAll();
		this.installStatus.add(Ui.flowOf(Ui.chip("Version " + version, Ui.ChipKind.OK), Ui.chip(kind, Ui.ChipKind.OK),
				Ui.chip("Language " + language, Ui.ChipKind.OK)));
		this.installCard.setColors(Theme.PANEL, Theme.BRONZE);
		setPrepareAvailable(true);
		this.createButton.setEnabled(true);
		refresh();
	}

	void showInstallProblem(final Path tried, final String message, final boolean nothingFound) {
		this.subtitle.setText(nothingFound ? "No install was found in the usual places. Pick its folder once; it is "
				+ "remembered." : "This folder can't be used. Pick another one.");
		this.installField.setText(tried == null ? "" : tried.toString());
		this.installStatus.removeAll();
		if (message != null) {
			final RoundPanel error = new RoundPanel(new BorderLayout(8, 0), Theme.ERR_BG, Theme.ERR_EDGE, 0, 8, 12);
			final JLabel icon = new JLabel(new Glyph(Glyph.Shape.CROSS, 13, Theme.ERR));
			icon.setVerticalAlignment(JLabel.TOP);
			error.add(icon, BorderLayout.WEST);
			error.add(Ui.text(message, Theme.ERR), BorderLayout.CENTER);
			this.installStatus.add(error);
		}
		this.installStatus.add(new WrapText("Tip: in the game launcher, open the game's settings and use \"Show in "
				+ Platform.fileManagerName() + "\". That is the folder to pick.", Theme.body(12.5f), Theme.MUTED));
		this.installCard.setColors(Theme.PANEL, Theme.ERR_EDGE);
		setPrepareAvailable(false);
		this.createButton.setEnabled(false);
		refresh();
	}

	private void setPrepareAvailable(final boolean available) {
		this.prepareBody.setVisible(available);
		this.preparePlaceholder.setVisible(!available);
		this.prepareCard.setColors(available ? Theme.PANEL : Theme.PANEL_2, available ? Theme.BRONZE : Theme.RULE);
	}

	/** Sizes of both choices; the Reforged one is "" when the install has no storage the launcher reads in place. */
	void setSizes(final String classicSize, final String reforgedSize) {
		this.classicRow.setSize(classicSize);
		this.reforgedRow.setSize(reforgedSize);
	}

	/**
	 * @param why shown in place of the description when the choice is not available
	 */
	void setReforgedAvailable(final boolean available, final String why) {
		this.reforgedRow.setEnabled(available);
		this.reforgedRow.setDescription(available
				? "The game's own storage with every graphics set. The launcher reads it in place."
				: why);
		if (!available) {
			this.classic.setSelected(true);
		}
		refreshChoice();
	}

	void setOutputFolder(final Path folder) {
		this.outputFolder = folder;
		showTarget();
	}

	private void showTarget() {
		if (this.outputFolder != null) {
			this.outputField.setText(this.outputFolder.resolve(getChoice() == Choice.CLASSIC ? "w3-data-classic.zip"
					: com.nikoltu.w3prep.StorageCopy.FOLDER_NAME).toString());
		}
	}

	void setSummary(final String text) {
		this.summary.setText(text);
		refresh();
	}

	void setPackageError(final String message) {
		this.packageError.removeAll();
		if (message != null) {
			this.packageError.add(Ui.notice(message, Theme.ERR_BG, Theme.ERR));
		}
		refresh();
	}

	Choice getChoice() {
		return this.reforged.isSelected() && this.reforged.isEnabled() ? Choice.REFORGED : Choice.CLASSIC;
	}

	boolean isCinematics() {
		return this.cinematics.isSelected() && this.cinematics.isEnabled();
	}

	void selectReforged() {
		this.reforged.setSelected(true);
		refreshChoice();
	}

	void setCinematics(final boolean selected) {
		this.cinematics.setSelected(selected);
	}

	void onOptionsChanged(final Runnable listener) {
		this.classic.addActionListener(e -> listener.run());
		this.reforged.addActionListener(e -> listener.run());
		this.cinematics.addActionListener(e -> listener.run());
	}

	private void refreshChoice() {
		this.cinematics.setEnabled(getChoice() == Choice.CLASSIC);
		showTarget();
		refresh();
	}

	private void refresh() {
		revalidate();
		repaint();
		// The tiles' wrapped descriptions learn their width only from the first layout pass.
		javax.swing.SwingUtilities.invokeLater(() -> {
			invalidateTree(this.classicRow);
			invalidateTree(this.reforgedRow);
			revalidate();
			repaint();
		});
	}

	private static void invalidateTree(final java.awt.Component component) {
		component.invalidate();
		if (component instanceof java.awt.Container) {
			for (final java.awt.Component child : ((java.awt.Container) component).getComponents()) {
				invalidateTree(child);
			}
		}
	}
}
