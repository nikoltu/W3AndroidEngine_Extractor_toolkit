package com.nikoltu.w3prep.ui;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import com.nikoltu.w3prep.AppLog;
import com.nikoltu.w3prep.Packer;
import com.nikoltu.w3prep.Progress;
import com.nikoltu.w3prep.ReadFailure;

public final class ScreenshotHarness {
	private ScreenshotHarness() {
	}

	public static void main(final String[] args) throws Exception {
		final File out = new File(args[0]);
		out.mkdirs();
		SwingUtilities.invokeAndWait(Theme::install);
		final Path install = Paths.get("C:\\Program Files (x86)\\Warcraft III");
		final Path zip = Paths.get("C:\\Users\\Player\\Downloads\\w3-data-classic.zip");

		final Path folderOut = Paths.get("C:\\Users\\Player\\Downloads");
		shoot(out, "1-ready", 600, () -> {
			final ReadyScreen ready = new ReadyScreen();
			ready.showFound(install, "3.0.1.24371", "enUS", "CASC storage");
			ready.setReforgedAvailable(true, "");
			ready.setSizes("2.15 GB", "33.14 GB");
			ready.setOutputFolder(folderOut);
			ready.setSummary("21 782 files · 2.15 GB · about 48 s · 184 GB free on C:");
			return ready;
		}, null);
		shoot(out, "1a-reforged", 600, () -> {
			final ReadyScreen ready = new ReadyScreen();
			ready.showFound(install, "3.0.1.24371", "enUS", "CASC storage");
			ready.setReforgedAvailable(true, "");
			ready.setSizes("2.15 GB", "33.14 GB");
			ready.setOutputFolder(folderOut);
			ready.selectReforged();
			ready.setSummary("256 files · 33.14 GB · about 12 min · 184 GB free on C:");
			return ready;
		}, null);
		shoot(out, "1b-mpq", 600, () -> {
			final ReadyScreen ready = new ReadyScreen();
			ready.showFound(Paths.get("D:\\Games\\Warcraft III 1.27"), "1.27.1.7085", "esES", "MPQ archives");
			ready.setReforgedAvailable(false, "Needs Warcraft III 1.31 or newer. This game keeps its files in MPQ "
					+ "archives; Classic has them all.");
			ready.setSizes("1.14 GB", "–");
			ready.setOutputFolder(folderOut);
			ready.setCinematics(true);
			ready.setSummary("17 216 files · 1.14 GB · about 1 min · 184 GB free on C:");
			return ready;
		}, null);
		shoot(out, "1c-not-found", 600, () -> {
			final ReadyScreen ready = new ReadyScreen();
			ready.showInstallProblem(Paths.get("E:\\Games\\Downloads"),
					"This folder has neither .build.info nor war3.mpq. Pick the Warcraft III folder: the one with Data "
							+ "and .build.info, or an old one with war3.mpq.",
					true);
			return ready;
		}, null);
		final Progress progress = new Progress(2_308_000_000L, 21782, false);
		progress.setPhase(Progress.Phase.COPY);
		for (int i = 0; i < 11600; i++) {
			progress.fileCopied(88_000);
		}
		progress.setCurrentFile("war3.w3mod\\sound\\units\\human\\footman\\footmanyes2.ogg");
		shoot(out, "2-working", 600, () -> {
			final WorkingScreen working = new WorkingScreen();
			working.reset(false);
			working.update(progress, 20_000, 58_000_000);
			return working;
		}, null);
		shoot(out, "2a-confirm", 600, () -> {
			final WorkingScreen working = new WorkingScreen();
			working.reset(false);
			working.update(progress, 20_000, 58_000_000);
			return working;
		}, frame -> new ConfirmOverlay(frame.getRootPane()).ask("Stop and delete the unfinished files?",
				"What was written so far is deleted. Your game install is not affected. You can start again any "
						+ "time.",
				"Keep going", "Stop and delete", () -> {
				}));
		shoot(out, "3-done", 600, () -> {
			final DoneScreen done = new DoneScreen(AppLog.open(false));
			done.show(new Packer.Outcome(List.of(zip), List.of(), 21782, 2_308_000_000L, null, true));
			done.pinDevice(com.nikoltu.w3prep.Adb.parseDevices("R52T1234ABC device model:SM_S908B").get(0));
			return done;
		}, null);
		shoot(out, "3a-done-reforged", 600, () -> {
			final DoneScreen done = new DoneScreen(AppLog.open(false));
			done.showCopy(folderOut.resolve("Warcraft III"), 256, 35_586_915_693L);
			done.pinDevice(com.nikoltu.w3prep.Adb.parseDevices("R52T1234ABC device model:SM_S908B").get(0));
			return done;
		}, null);
		shoot(out, "2b-failed", 600, () -> {
			final FailedScreen failed = new FailedScreen();
			failed.showReadFailures(List.of(new ReadFailure("units/orc/grunt/grunt.mdx", "content does not match the install"),
					new ReadFailure("sound/music/mp3music/orc1.mp3", "data missing from storage"),
					new ReadFailure("replaceabletextures/teamcolor/teamcolor03.blp", "data missing from storage"),
					new ReadFailure("a", "b"), new ReadFailure("c", "d")));
			return failed;
		}, null);
		SwingUtilities.invokeAndWait(() -> banner(new File(out, "banner.png")));
		System.exit(0);
	}

	/** The README's banner: the launcher's sky and bronze frame, the tool's own icon, no game art. */
	private static void banner(final File file) {
		final int w = 1280;
		final int h = 320;
		final BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = image.createGraphics();
		g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
				java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
				java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(w * 0.5f, h * 0.35f), w * 0.6f,
				new float[] { 0f, 0.5f, 1f }, new java.awt.Color[] { Theme.SKY_TOP, Theme.SKY_MIDDLE, Theme.SKY_EDGE }));
		g.fillRect(0, 0, w, h);
		g.setColor(Theme.BRONZE);
		g.drawRect(10, 10, w - 21, h - 21);
		g.drawRect(11, 11, w - 23, h - 23);
		g.setColor(Theme.BRONZE_INNER);
		g.drawRect(12, 12, w - 25, h - 25);
		try {
			final java.awt.Image icon = ImageIO.read(new File("packaging/icon-256.png"));
			g.drawImage(icon, 70, (h - 190) / 2, 190, 190, null);
		} catch (final java.io.IOException e) {
			throw new RuntimeException(e);
		}
		final int x = 300;
		g.setFont(Theme.serif(58f));
		g.setColor(Theme.GOLD);
		g.drawString("Reforged Extractor toolkit", x, 140);
		g.setFont(Theme.body(23f));
		g.setColor(Theme.TEXT);
		g.drawString("Prepares the files of your own Warcraft III", x, 186);
		g.drawString("for the Warsmash engine on Android.", x, 218);
		g.setFont(Theme.serif(17f));
		int chip = x;
		for (final String text : new String[] { "Classic ZIP", "Reforged / DE", "Transfer to device" }) {
			final int width = g.getFontMetrics().stringWidth(text) + 28;
			g.setColor(Theme.PANEL);
			g.fillRect(chip, 244, width, 32);
			g.setColor(Theme.BRONZE);
			g.drawRect(chip, 244, width - 1, 31);
			g.setColor(Theme.GOLD);
			g.drawString(text, chip + 14, 266);
			chip += width + 12;
		}
		g.dispose();
		try {
			ImageIO.write(image, "png", file);
		} catch (final java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}

	interface Builder {
		JPanel build();
	}

	interface After {
		void run(JFrame frame);
	}

	private static void shoot(final File out, final String name, final int height, final Builder builder,
			final After after) throws Exception {
		final JFrame[] holder = new JFrame[1];
		SwingUtilities.invokeAndWait(() -> {
			final JFrame frame = new JFrame("Reforged Extractor toolkit");
			final JPanel screen = builder.build();
			final JPanel content = new SkyPanel(new java.awt.BorderLayout());
			content.add(screen);
			frame.setContentPane(content);
			frame.setSize(760, height);
			frame.setVisible(true);
			frame.getRootPane().setFocusable(true);
			frame.getRootPane().requestFocusInWindow();
			if (after != null) {
				after.run(frame);
			}
			holder[0] = frame;
		});
		Thread.sleep(300);
		SwingUtilities.invokeAndWait(() -> holder[0].getContentPane().revalidate());
		Thread.sleep(300);
		// As the app does: the window takes the height its screen needs.
		for (int pass = 0; pass < 2; pass++) {
			SwingUtilities.invokeAndWait(() -> {
				final JFrame frame = holder[0];
				final int chrome = frame.getHeight() - frame.getContentPane().getHeight();
				frame.setSize(frame.getWidth(), frame.getContentPane().getComponent(0).getPreferredSize().height + chrome);
				frame.validate();
			});
			Thread.sleep(300);
		}
		SwingUtilities.invokeAndWait(() -> {
			final JFrame frame = holder[0];
			final java.awt.Container root = frame.getRootPane();
			final BufferedImage image = new BufferedImage(root.getWidth(), root.getHeight(), BufferedImage.TYPE_INT_RGB);
			final Graphics2D g = image.createGraphics();
			root.paint(g);
			g.dispose();
			try {
				ImageIO.write(image, "png", new File(out, name + ".png"));
			} catch (final java.io.IOException e) {
				throw new RuntimeException(e);
			}
			frame.dispose();
		});
	}
}
