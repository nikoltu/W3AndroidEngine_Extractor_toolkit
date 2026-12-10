package com.nikoltu.w3prep.ui;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;

import com.nikoltu.w3prep.Adb;
import com.nikoltu.w3prep.AppLog;
import com.nikoltu.w3prep.Packer;
import com.nikoltu.w3prep.Sizes;

final class DoneScreen extends JPanel {
	private static final long serialVersionUID = 1L;
	final JButton showInFolderButton = Ui.button("Show in folder");
	final JButton readmeButton = Ui.link("Open README", null);
	final JButton closeButton = Ui.button("Close");

	private final JLabel title = Ui.title("");
	private final WrapText summary = Ui.sub("");
	private final javax.swing.JTextField pathField = Ui.pathField("Prepared files");
	private final JPanel extras = Ui.column(4);
	private final JPanel cards = new JPanel(new GridLayout(1, 2, 14, 0));
	private final RoundPanel stepsCard = Ui.card();
	private final RoundPanel adbCard = Ui.card();
	private final AppLog log;
	private final WrapText warning = Ui.text("", Theme.WARN);
	private final RoundPanel warningStrip = Ui.notice("", Theme.WARN_BG, Theme.WARN);
	private Path packageFile;
	private Adb adb;
	/** Set for the README's screenshots, which show a connected device without asking adb. */
	private Adb.Device pinned;

	DoneScreen(final AppLog log) {
		super(new BorderLayout());
		this.log = log;
		setOpaque(false);
		final JPanel body = Ui.column(12);
		body.setBorder(BorderFactory.createEmptyBorder(14, 24, 12, 24));

		final JLabel badge = new JLabel(new Glyph(Glyph.Shape.CHECK, 40, Theme.OK, Theme.OK_BG));
		final JPanel titles = Ui.column(2);
		titles.add(this.title);
		titles.add(this.summary);
		final JPanel header = new JPanel(new BorderLayout(14, 0));
		header.setOpaque(false);
		header.add(badge, BorderLayout.WEST);
		header.add(titles, BorderLayout.CENTER);
		body.add(header);

		body.add(Ui.fieldRow(this.pathField, this.showInFolderButton));
		body.add(this.extras);

		this.cards.setOpaque(false);
		this.cards.add(this.stepsCard);
		body.add(this.cards);
		this.warningStrip.removeAll();
		this.warningStrip.add(this.warning);
		body.add(this.warningStrip);

		final JPanel spacer = new JPanel();
		spacer.setOpaque(false);
		body.add(spacer, ColumnLayout.FILL);
		final JPanel bottom = new JPanel(new BorderLayout());
		bottom.setOpaque(false);
		bottom.add(this.readmeButton, BorderLayout.WEST);
		bottom.add(this.closeButton, BorderLayout.EAST);
		body.add(bottom);
		add(body, BorderLayout.CENTER);
	}

	private void addStep(final int number, final String text) {
		final JPanel row = new JPanel(new BorderLayout(8, 0));
		row.setOpaque(false);
		final JLabel index = Ui.label(number + ".", Theme.bold(13f), Theme.GOLD);
		index.setVerticalAlignment(JLabel.TOP);
		row.add(index, BorderLayout.WEST);
		row.add(Ui.text(text, Theme.SOFT), BorderLayout.CENTER);
		this.stepsCard.add(row);
	}

	private void showSteps(final String... steps) {
		this.stepsCard.removeAll();
		this.stepsCard.add(Ui.heading("Put it on the Android device"));
		for (int i = 0; i < steps.length; i++) {
			addStep(i + 1, steps[i]);
		}
	}

	void show(final Packer.Outcome outcome) {
		this.packageFile = outcome.getPackages().get(0);
		this.title.setText("Your game files are ready");
		this.summary.setText("Classic · " + Sizes.count(outcome.getFileCount()) + " files · "
				+ Sizes.format(outcome.getByteCount())
				+ (outcome.isBlocksChecked() ? " · every file matched the game install and was read back"
						: " · every file was read back and checked"));
		this.pathField.setText(this.packageFile.toString());
		showSteps("Connect the device by USB and choose File transfer, or use Transfer to device.",
				"Copy " + this.packageFile.getFileName() + " into the device's Download folder.",
				"Start Warsmash. On Setting up Warcraft III, tap Import file and pick the ZIP.",
				"When the import is done, you can delete the ZIP from Download.");
		this.warning.setText("Don't unpack the ZIP, on the PC or on the device: the launcher unpacks and checks it by "
				+ "itself, and one file copies much faster than thousands.");
		this.extras.removeAll();
		if (outcome.getPackages().size() > 1) {
			final String others = outcome.getPackages().subList(1, outcome.getPackages().size()).stream()
					.map(path -> path.getFileName().toString()).collect(Collectors.joining(", "));
			this.extras.add(Ui.text("Also made, in the same folder: " + others
					+ ". Import them with Import ZIP too, after the Classic package; Warsmash adds them next to Classic.", Theme.SOFT));
		}
		if (outcome.getDesktopIni() != null) {
			this.extras.add(Ui.text("Desktop build: plain folder and " + outcome.getDesktopIni().getFileName()
					+ " written next to the package.", Theme.SOFT));
		}
		if (!outcome.getLeftOut().isEmpty()) {
			int notDownloaded = 0;
			for (final com.nikoltu.w3prep.ReadFailure file : outcome.getLeftOut()) {
				if (file.getReason().startsWith("not downloaded")) {
					notDownloaded++;
				}
			}
			final int unreadable = outcome.getLeftOut().size() - notDownloaded;
			final StringBuilder text = new StringBuilder();
			text.append(Sizes.count(outcome.getLeftOut().size())).append(" files were left out");
			if ((notDownloaded > 0) && (unreadable > 0)) {
				text.append(" (").append(Sizes.count(notDownloaded)).append(" not downloaded by the game yet, ")
						.append(Sizes.count(unreadable)).append(" could not be read)");
			} else if (notDownloaded > 0) {
				text.append(" because the game has not downloaded them yet");
			}
			text.append(". They are listed in the package's manifest. To include them, let the game launcher finish "
					+ "all downloads, then make the package again.");
			this.extras.add(Ui.notice(text.toString(), Theme.WARN_BG, Theme.WARN));
		}
		this.extras.setVisible(this.extras.getComponentCount() > 0);
		checkAdb();
	}

	/** The Reforged/DE result: a copy of the game's storage that the launcher reads in place. */
	void showCopy(final Path folder, final int files, final long bytes) {
		this.packageFile = folder;
		this.title.setText("Your game files are ready");
		this.summary.setText("Reforged / DE · " + Sizes.count(files) + " files · " + Sizes.format(bytes)
				+ " · every file was read back and checked");
		this.pathField.setText(folder.toString());
		showSteps("Connect the device by USB and choose File transfer, or use Transfer to device.",
				"Copy the whole " + folder.getFileName() + " folder into the device's Download folder.",
				"Start Warsmash. On Setting up Warcraft III, tap Choose folder, pick Download › "
						+ folder.getFileName() + " and allow access when asked.",
				"Tap Continue. The game reads this folder in place, so keep it on the device.");
		this.warning.setText("Copy the folder as it is. Its files are the game's own storage; renaming or leaving "
				+ "out a file makes it unreadable.");
		this.extras.removeAll();
		this.extras.setVisible(false);
		checkAdb();
	}

	private void checkAdb() {
		this.adbCard.removeAll();
		this.cards.remove(this.adbCard);
		this.cards.setLayout(new GridLayout(1, 1));
		revalidate();
		repaint();
		new Thread(() -> {
			final Adb found = Adb.find();
			List<Adb.Device> devices = null;
			String problem = null;
			if (found != null) {
				try {
					devices = found.devices();
				} catch (final Exception e) {
					problem = "adb did not answer.";
				}
			}
			final List<Adb.Device> result = devices;
			final String error = problem;
			SwingUtilities.invokeLater(() -> showAdb(found, result, error));
		}, "adb-check").start();
	}

	void pinDevice(final Adb.Device device) {
		this.pinned = device;
		showAdb(null, List.of(device), null);
	}

	private void showAdb(final Adb found, final List<Adb.Device> devices, final String problem) {
		if ((this.pinned != null) && (devices != null) && !devices.contains(this.pinned)) {
			return;
		}
		this.adb = found;
		if ((found == null) && (this.pinned == null)) {
			return;
		}
		this.adbCard.removeAll();
		final JPanel head = new JPanel(new BorderLayout());
		head.setOpaque(false);
		head.add(Ui.heading("Transfer to device"), BorderLayout.WEST);
		head.add(Ui.label("ADB", Theme.bold(10.5f), Theme.MUTED), BorderLayout.EAST);
		this.adbCard.add(head);

		final List<Adb.Device> ready = devices == null ? List.of()
				: devices.stream().filter(Adb.Device::isReady).collect(Collectors.toList());
		if (problem != null) {
			this.adbCard.add(Ui.text(problem, Theme.MUTED));
			this.adbCard.add(checkAgain());
		} else if (ready.size() == 1) {
			final Adb.Device device = ready.get(0);
			this.adbCard.add(Ui.flowOf(Ui.chip(device.getName() + " connected", Ui.ChipKind.OK)));
			this.adbCard.add(Ui.label("Runs your own adb.exe:", Theme.body(12f), Theme.MUTED));
			final RoundPanel command = new RoundPanel(new BorderLayout(), Theme.PANEL_2, Theme.RULE, 0, 7, 10);
			command.add(new WrapText(Adb.pushCommand(this.packageFile), Theme.mono(), Theme.SOFT));
			this.adbCard.add(command);
			final JButton send = Ui.primary("Transfer to device");
			send.addActionListener(e -> send(device, send));
			this.adbCard.add(Ui.centered(0, send));
			this.adbCard.add(Ui.label("It goes to the Download folder. Then steps 3 and 4.", Theme.body(12f),
					Theme.MUTED));
		} else {
			final boolean unauthorized = devices != null
					&& devices.stream().anyMatch(device -> "unauthorized".equals(device.getState()));
			final String text = ready.size() > 1 ? "More than one device is connected. Unplug the others."
					: unauthorized ? "Allow USB debugging on the device when it asks."
							: "No Android device found. Connect it with USB debugging turned on.";
			this.adbCard.add(Ui.text(text, Theme.MUTED));
			this.adbCard.add(checkAgain());
		}
		this.cards.setLayout(new GridLayout(1, 2, 14, 0));
		if (this.adbCard.getParent() == null) {
			this.cards.add(this.adbCard);
		}
		revalidate();
		repaint();
	}

	private JPanel checkAgain() {
		final JButton again = Ui.button("Check again");
		again.addActionListener(e -> checkAdb());
		return Ui.centered(0, again);
	}

	private void send(final Adb.Device device, final JButton send) {
		send.setEnabled(false);
		final JProgressBar bar = new JProgressBar(0, 1000);
		bar.setPreferredSize(new java.awt.Dimension(10, 8));
		final JLabel status = Ui.label("Transferring…", Theme.body(12f), Theme.SOFT);
		this.adbCard.add(bar);
		this.adbCard.add(status);
		revalidate();
		final Path file = this.packageFile;
		new Thread(() -> {
			String error = null;
			try {
				final long total = sizeOf(file);
				this.log.info(Adb.pushCommand(file) + " → " + device.getName());
				this.adb.push(device, file, arrived -> SwingUtilities.invokeLater(() -> {
					if (arrived >= 0) {
						bar.setValue((int) ((arrived * 1000) / Math.max(1, total)));
						status.setText("Transferring… " + Sizes.format(arrived) + " / " + Sizes.format(total));
					}
				}));
				this.log.info("sent to " + device.getName());
			} catch (final Exception e) {
				error = e.getMessage();
				this.log.info("adb push failed: " + error);
			}
			final String failure = error;
			SwingUtilities.invokeLater(() -> {
				if (failure == null) {
					bar.setValue(1000);
					status.setText("On " + device.getName() + ", in the Download folder.");
					status.setForeground(Theme.OK);
				} else {
					status.setText("<html>The device did not accept the files (" + failure + "). Check the cable and "
							+ "that the device is unlocked, then transfer again, or copy by USB.</html>");
					status.setForeground(Theme.ERR);
					send.setEnabled(true);
				}
				revalidate();
			});
		}, "adb-push").start();
	}

	private static long sizeOf(final Path path) throws java.io.IOException {
		if (!Files.isDirectory(path)) {
			return Files.size(path);
		}
		try (java.util.stream.Stream<Path> walk = Files.walk(path)) {
			long total = 0;
			for (final Path file : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
				total += Files.size(file);
			}
			return total;
		}
	}

	Path getPackageFile() {
		return this.packageFile;
	}
}
