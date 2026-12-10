package com.nikoltu.w3prep.ui;

import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import javax.imageio.ImageIO;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;

import com.nikoltu.w3prep.Analysis;
import com.nikoltu.w3prep.AppInfo;
import com.nikoltu.w3prep.AppLog;
import com.nikoltu.w3prep.GameInstall;
import com.nikoltu.w3prep.GraphicsSet;
import com.nikoltu.w3prep.PackCancelledException;
import com.nikoltu.w3prep.PackException;
import com.nikoltu.w3prep.PackOptions;
import com.nikoltu.w3prep.PackPlan;
import com.nikoltu.w3prep.Platform;
import com.nikoltu.w3prep.Packer;
import com.nikoltu.w3prep.Progress;
import com.nikoltu.w3prep.Settings;
import com.nikoltu.w3prep.Sizes;
import com.nikoltu.w3prep.StorageCopy;

public final class MainWindow {
	private static final String READY = "ready";
	private static final String WORKING = "working";
	private static final String DONE = "done";
	private static final String FAILED = "failed";
	private static final double ESTIMATED_BYTES_PER_SECOND = 55e6;

	private final JFrame frame = new JFrame(AppInfo.NAME + " " + AppInfo.fullVersion());
	private final CardLayout cards = new CardLayout();
	private final JPanel screens = new SkyPanel(this.cards);
	private final AppLog log = AppLog.open(false);
	private final Settings settings = Settings.load();
	private final ReadyScreen ready = new ReadyScreen();
	private final WorkingScreen working = new WorkingScreen();
	private final DoneScreen done = new DoneScreen(this.log);
	private final FailedScreen failed = new FailedScreen();
	private final ConfirmOverlay overlay;

	private Analysis analysis;
	private StorageCopy.Plan storagePlan;
	private Path outputFolder;
	private Progress progress;
	private Thread worker;
	private Timer timer;
	private boolean exitAfterStop;
	private long startedAt;
	private final Deque<long[]> speedSamples = new ArrayDeque<>();

	private MainWindow() {
		this.overlay = new ConfirmOverlay(this.frame.getRootPane());
		this.screens.add(this.ready, READY);
		this.screens.add(this.working, WORKING);
		this.screens.add(this.done, DONE);
		this.screens.add(this.failed, FAILED);
		this.frame.setContentPane(this.screens);
		this.frame.setIconImages(loadIcons());
		this.frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
		this.frame.addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(final WindowEvent e) {
				requestClose();
			}
		});
		this.frame.setMinimumSize(new Dimension(680, 420));
		this.frame.setSize(760, 600);
		this.frame.setLocationRelativeTo(null);
		wire();
	}

	public static void start() {
		SwingUtilities.invokeLater(() -> {
			Theme.install();
			final MainWindow window = new MainWindow();
			window.frame.setVisible(true);
			window.show(READY);
			window.log.info(AppInfo.NAME + " " + AppInfo.fullVersion() + " started on " + System.getProperty("os.name")
					+ ", Java " + System.getProperty("java.version"));
			window.findInstall();
		});
	}

	private void wire() {
		final Path savedOutput = this.settings.getOutputFolder();
		this.outputFolder = (savedOutput != null) && Files.isDirectory(savedOutput) ? savedOutput
				: GameInstall.defaultOutputFolder();
		this.ready.setOutputFolder(this.outputFolder);

		this.ready.helpButton.addActionListener(e -> openReadme());
		this.ready.logButton.addActionListener(e -> openFolder(AppInfo.logFolder()));
		this.ready.chooseInstallButton.addActionListener(e -> chooseInstall());
		this.ready.changeOutputButton.addActionListener(e -> chooseOutput());
		this.ready.createButton.addActionListener(e -> startRun(false));
		this.ready.onOptionsChanged(this::updateSummary);

		this.working.cancelButton.addActionListener(e -> confirmStop(false));

		this.done.showInFolderButton.addActionListener(e -> showInFolder(this.done.getPackageFile()));
		this.done.readmeButton.addActionListener(e -> openReadme());
		this.done.closeButton.addActionListener(e -> exit());

		this.failed.copyButton.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard()
				.setContents(new StringSelection(this.failed.getDetails() + System.lineSeparator() + "Log: "
						+ (this.log.getFile() == null ? "-" : this.log.getFile())), null));
		this.failed.backButton.addActionListener(e -> show(READY));
		this.failed.retryButton.addActionListener(e -> startRun(false));
		this.failed.skipButton.addActionListener(e -> startRun(true));
	}

	private void findInstall() {
		this.ready.showChecking(null);
		runInBackground(() -> {
			final Path found = GameInstall.locate(this.settings.getInstallFolder());
			SwingUtilities.invokeLater(() -> {
				if (found == null) {
					this.log.info("no install found in the usual places");
					this.ready.showInstallProblem(null, null, true);
					fitHeight();
				} else {
					openInstall(found);
				}
			});
		});
	}

	private void chooseInstall() {
		final JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Choose the game install folder");
		chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		if (this.analysis != null) {
			chooser.setCurrentDirectory(this.analysis.getInstall().toFile());
		}
		if (chooser.showOpenDialog(this.frame) == JFileChooser.APPROVE_OPTION) {
			final Path picked = chooser.getSelectedFile().toPath();
			try {
				openInstall(GameInstall.resolve(picked));
			} catch (final PackException e) {
				this.log.info("picked " + picked + ": " + e.getMessage());
				closeAnalysis();
				this.ready.showInstallProblem(picked, e.getMessage(), false);
				fitHeight();
			}
		}
	}

	private void openInstall(final Path install) {
		this.ready.showChecking(install);
		closeAnalysis();
		runInBackground(() -> {
			try {
				final Analysis opened = Analysis.open(install);
				opened.planClassic(PackOptions.defaults());
				SwingUtilities.invokeLater(() -> {
					this.analysis = opened;
					this.settings.setInstallFolder(install);
					this.settings.save();
					this.log.info("install " + install + ", version " + opened.getVersion() + ", language " + opened.getLocale());
					for (final String line : opened.describeUnreadableNames()) {
						this.log.info(line);
					}
					this.ready.showFound(install, opened.getVersion(), opened.getLocale(),
							opened.isOldGame() ? "MPQ archives" : "CASC storage");
					updateSizes();
					updateSummary();
					fitHeight();
				});
			} catch (final PackException e) {
				this.log.error("install " + install + ": " + e.getMessage(), e.getCause() == null ? e : e.getCause());
				SwingUtilities.invokeLater(() -> {
					this.ready.showInstallProblem(install, e.getMessage(), false);
					fitHeight();
				});
			}
		});
	}

	private void closeAnalysis() {
		this.storagePlan = null;
		if (this.analysis != null) {
			try {
				this.analysis.close();
			} catch (final IOException e) {
			}
			this.analysis = null;
		}
	}

	private PackOptions classicOptions() {
		return new PackOptions(PackOptions.Content.FULL_CLASSIC, this.ready.isCinematics(),
				java.util.EnumSet.noneOf(GraphicsSet.class), false);
	}

	private void updateSizes() {
		String classicSize = "";
		try {
			classicSize = Sizes.format(this.analysis.planClassic(classicOptions()).getTotalBytes());
		} catch (final PackException e) {
			// shown by the summary
		}
		this.storagePlan = null;
		String reforgedSize = "–";
		if (StorageCopy.isSupported(this.analysis)) {
			try {
				this.storagePlan = StorageCopy.plan(this.analysis.getInstall());
				reforgedSize = Sizes.format(this.storagePlan.getTotalBytes());
				this.ready.setReforgedAvailable(true, "");
			} catch (final IOException e) {
				this.log.info("storage of " + this.analysis.getInstall() + " can't be listed: " + e.getMessage());
				this.ready.setReforgedAvailable(false, "The game's storage could not be listed (" + e.getMessage()
						+ ").");
			}
		} else {
			this.ready.setReforgedAvailable(false, this.analysis.isOldGame()
					? "Needs Warcraft III 1.31 or newer. This game keeps its files in MPQ archives; Classic has them all."
					: "Needs Warcraft III 1.31 or newer. The launcher can't read the storage of "
							+ this.analysis.getVersion() + " in place; Classic has its files.");
		}
		this.ready.setSizes(classicSize, reforgedSize);
	}

	private void updateSummary() {
		this.ready.setPackageError(null);
		if (this.analysis == null) {
			return;
		}
		try {
			final long bytes;
			final int files;
			if (this.ready.getChoice() == ReadyScreen.Choice.REFORGED) {
				bytes = this.storagePlan.getTotalBytes();
				files = this.storagePlan.getFileCount();
			} else {
				final PackPlan classic = this.analysis.planClassic(classicOptions());
				bytes = classic.getTotalBytes();
				files = classic.getFileCount();
				this.ready.setSizes(Sizes.format(bytes), this.storagePlan == null ? "–"
						: Sizes.format(this.storagePlan.getTotalBytes()));
			}
			final StringBuilder text = new StringBuilder();
			text.append(Sizes.count(files)).append(" files · ").append(Sizes.format(bytes));
			final long seconds = (long) ((bytes * 1.15) / ESTIMATED_BYTES_PER_SECOND);
			text.append(" · ").append(Sizes.duration(seconds));
			final long free = GameInstall.freeSpace(this.outputFolder);
			if (free >= 0) {
				text.append(" · ").append(Sizes.format(free)).append(" free on ")
						.append(GameInstall.driveName(this.outputFolder));
			}
			this.ready.setSummary(text.toString());
			this.ready.createButton.setEnabled(true);
		} catch (final PackException e) {
			this.ready.setSummary("");
			this.ready.setPackageError(e.getMessage());
			this.ready.createButton.setEnabled(false);
		}
	}

	private void chooseOutput() {
		final JFileChooser chooser = new JFileChooser(this.outputFolder.toFile());
		chooser.setDialogTitle("Choose where to save the game files");
		chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		if (chooser.showOpenDialog(this.frame) == JFileChooser.APPROVE_OPTION) {
			this.outputFolder = chooser.getSelectedFile().toPath();
			this.settings.setOutputFolder(this.outputFolder);
			this.settings.save();
			this.ready.setOutputFolder(this.outputFolder);
			updateSummary();
		}
	}

	private void startRun(final boolean allowMissing) {
		if (this.analysis == null) {
			show(READY);
			return;
		}
		if (this.ready.getChoice() == ReadyScreen.Choice.REFORGED) {
			startCopy();
			return;
		}
		final PackOptions options = classicOptions();
		final List<PackPlan> plans;
		try {
			plans = this.analysis.plans(options);
			long bytes = 0;
			for (final PackPlan plan : plans) {
				bytes += plan.getTotalBytes();
			}
			GameInstall.checkOutput(this.outputFolder, this.analysis.getInstall(), bytes);
		} catch (final PackException e) {
			show(READY);
			this.ready.setPackageError(e.getMessage());
			return;
		}
		long bytes = 0;
		int files = 0;
		for (final PackPlan plan : plans) {
			bytes += plan.getTotalBytes();
			files += plan.getFileCount();
		}
		final Progress run = begin(bytes, files, false);
		final Analysis current = this.analysis;
		final Path output = this.outputFolder;
		this.worker = new Thread(() -> {
			try {
				final Packer.Outcome outcome = Packer.run(current.getInstall(), current.getStorage(), plans, output,
						options, run, this.log, allowMissing);
				SwingUtilities.invokeLater(() -> finished(outcome));
			} catch (final PackCancelledException e) {
				this.log.info("cancelled, unfinished package deleted");
				SwingUtilities.invokeLater(this::stopped);
			} catch (final PackException e) {
				this.log.info(e.getMessage());
				SwingUtilities.invokeLater(() -> failedWith(e));
			} catch (final IOException | RuntimeException e) {
				this.log.error("could not write the package", e);
				SwingUtilities.invokeLater(() -> writeFailed(e));
			}
		}, "packer");
		this.worker.start();
	}

	private void startCopy() {
		final StorageCopy.Plan plan = this.storagePlan;
		if (plan == null) {
			show(READY);
			return;
		}
		final Progress run = begin(plan.getTotalBytes(), plan.getFileCount(), true);
		final Path output = this.outputFolder;
		this.worker = new Thread(() -> {
			try {
				this.log.info("copying the game's storage, " + plan.getFileCount() + " files, "
						+ Sizes.format(plan.getTotalBytes()) + ", to " + output);
				final Path target = StorageCopy.copy(plan, output, run, this.log);
				this.log.info("storage copy done, " + target);
				SwingUtilities.invokeLater(() -> {
					endRun();
					this.done.showCopy(target, plan.getFileCount(), plan.getTotalBytes());
					show(DONE);
				});
			} catch (final PackCancelledException e) {
				this.log.info("cancelled, unfinished copy deleted");
				SwingUtilities.invokeLater(this::stopped);
			} catch (final PackException e) {
				this.log.info(e.getMessage());
				SwingUtilities.invokeLater(() -> failedWith(e));
			} catch (final IOException | RuntimeException e) {
				this.log.error("could not copy the game's storage", e);
				SwingUtilities.invokeLater(() -> writeFailed(e));
			}
		}, "storage-copy");
		this.worker.start();
	}

	private Progress begin(final long bytes, final int files, final boolean storageCopy) {
		final Progress run = new Progress(bytes, files, false);
		this.progress = run;
		this.working.reset(storageCopy);
		show(WORKING);
		this.startedAt = System.currentTimeMillis();
		this.speedSamples.clear();
		this.timer = new Timer(100, e -> tick());
		this.timer.start();
		return run;
	}

	private void tick() {
		if (this.progress == null) {
			return;
		}
		final long now = System.currentTimeMillis();
		this.speedSamples.addLast(new long[] { now, this.progress.getCopiedBytes() });
		while (!this.speedSamples.isEmpty() && (now - this.speedSamples.peekFirst()[0] > 30000)) {
			this.speedSamples.removeFirst();
		}
		long speed = 0;
		if (this.speedSamples.size() > 1) {
			final long[] first = this.speedSamples.peekFirst();
			final long[] last = this.speedSamples.peekLast();
			if (last[0] > first[0]) {
				speed = ((last[1] - first[1]) * 1000) / (last[0] - first[0]);
			}
		}
		this.working.update(this.progress, now - this.startedAt, speed);
		this.frame.setTitle(AppInfo.NAME + " · " + (int) Math.floor(this.progress.getFraction() * 100) + "%");
	}

	private void endRun() {
		if (this.timer != null) {
			this.timer.stop();
		}
		this.worker = null;
		this.progress = null;
		this.frame.setTitle(AppInfo.NAME + " " + AppInfo.fullVersion());
		this.overlay.close();
		if (this.exitAfterStop) {
			exit();
		}
	}

	private void finished(final Packer.Outcome outcome) {
		endRun();
		if (outcome.isSuccess()) {
			this.done.show(outcome);
			show(DONE);
		} else {
			this.failed.showReadFailures(outcome.getFailures());
			show(FAILED);
		}
	}

	private void stopped() {
		endRun();
		show(READY);
	}

	private void failedWith(final PackException e) {
		endRun();
		switch (e.getKind()) {
		case GAME_CHANGED:
			this.failed.showProblem("The game was updated while packing", e.getMessage(),
					"Let the game launcher finish its update, then press Try again. A full run takes a minute or two.",
					null);
			break;
		case NOT_ENOUGH_SPACE:
		case BAD_OUTPUT:
			show(READY);
			this.ready.setPackageError(e.getMessage());
			return;
		default:
			this.failed.showProblem("The game files were not prepared", e.getMessage(),
					"Check that the drive has free space and is not removed while packing, then try again.", null);
			break;
		}
		show(FAILED);
	}

	private void writeFailed(final Exception e) {
		endRun();
		final long free = GameInstall.freeSpace(this.outputFolder);
		this.failed.showProblem("The game files could not be written",
				"Writing to " + this.outputFolder + " failed (" + e.getMessage() + ").",
				"Check that the drive has free space (" + (free >= 0 ? Sizes.format(free) + " free now" : "unknown")
						+ ") and is not removed while working. Or choose another place to save to.",
				e.toString());
		show(FAILED);
	}

	private void confirmStop(final boolean thenExit) {
		this.overlay.ask("Stop and delete the unfinished files?",
				"What was written so far is deleted. Your game install is not affected. You can start again any "
						+ "time.",
				"Keep going", "Stop and delete", () -> {
					this.exitAfterStop = thenExit;
					if (this.progress != null) {
						this.progress.cancel();
						this.working.setCancelling();
					} else if (thenExit) {
						exit();
					}
				});
	}

	private void requestClose() {
		if (this.worker != null) {
			confirmStop(true);
		} else {
			exit();
		}
	}

	private void exit() {
		closeAnalysis();
		this.log.info("closed");
		this.frame.dispose();
		System.exit(0);
	}

	private void show(final String name) {
		this.cards.show(this.screens, name);
		final javax.swing.JButton main;
		switch (name) {
		case WORKING:
			main = this.working.cancelButton;
			break;
		case DONE:
			main = this.done.closeButton;
			break;
		case FAILED:
			main = this.failed.retryButton;
			break;
		default:
			main = this.ready.createButton;
			break;
		}
		this.frame.getRootPane().setDefaultButton(name.equals(WORKING) ? null : main);
		SwingUtilities.invokeLater(() -> {
			this.screens.revalidate();
			this.screens.repaint();
			main.requestFocusInWindow();
		});
		fitHeight();
	}

	/**
	 * The window takes the height its screen needs, so no screen shows an empty lower half. Twice, because wrapped
	 * text learns its width only from the first layout.
	 */
	private void fitHeight() {
		SwingUtilities.invokeLater(() -> {
			fitHeightNow();
			SwingUtilities.invokeLater(this::fitHeightNow);
		});
	}

	private void fitHeightNow() {
		java.awt.Component screen = null;
		for (final java.awt.Component child : this.screens.getComponents()) {
			if (child.isVisible()) {
				screen = child;
			}
		}
		if ((screen == null) || (this.screens.getHeight() <= 0)) {
			return;
		}
		this.screens.validate();
		final int chrome = this.frame.getHeight() - this.screens.getHeight();
		final int available = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().height;
		final int height = Math.max(this.frame.getMinimumSize().height,
				Math.min(available, screen.getPreferredSize().height + chrome));
		if (height != this.frame.getHeight()) {
			this.frame.setSize(this.frame.getWidth(), height);
			this.frame.validate();
		}
	}

	private static void runInBackground(final Runnable task) {
		final Thread thread = new Thread(task, "background");
		thread.setDaemon(true);
		thread.start();
	}

	private void openReadme() {
		final Path readme = AppInfo.readme();
		if (readme == null) {
			return;
		}
		try {
			Platform.open(readme);
		} catch (final IOException | RuntimeException e) {
			showInFolder(readme);
		}
	}

	private void openFolder(final Path folder) {
		try {
			Files.createDirectories(folder);
			Platform.open(folder);
		} catch (final IOException | RuntimeException e) {
			this.log.info("could not open " + folder + ": " + e.getMessage());
		}
	}

	private void showInFolder(final Path file) {
		if (file == null) {
			return;
		}
		try {
			Platform.reveal(file);
		} catch (final IOException | RuntimeException e) {
			openFolder(file.getParent());
		}
	}

	private static List<Image> loadIcons() {
		final List<Image> icons = new ArrayList<>();
		for (final int size : new int[] { 16, 24, 32, 48, 64, 256 }) {
			try (InputStream in = MainWindow.class.getResourceAsStream("/extractor/icon-" + size + ".png")) {
				if (in != null) {
					icons.add(ImageIO.read(in));
				}
			} catch (final IOException e) {
			}
		}
		return icons;
	}
}
