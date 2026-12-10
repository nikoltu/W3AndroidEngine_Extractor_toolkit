package com.nikoltu.w3prep;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

public final class Cli {
	private Cli() {
	}

	static final String USAGE = String.join(System.lineSeparator(),
			AppInfo.NAME + " " + AppInfo.fullVersion() + ", command line", "",
			"  --install <folder>   game install folder (default: found automatically); an old game's folder with",
			"                       war3.mpq works too",
			"  --out <folder>       where the game files go (default: Downloads)",
			"  --reforged           Reforged / DE: copy the game's storage (1.31 and newer) instead of making the",
			"                       Classic ZIP",
			"  --cinematics         Classic: include the cinematics",
			"  --dry-run            show what would be prepared, write nothing",
			"  --allow-missing      Classic: make the ZIP even if some files can't be read",
			"  --send               afterwards, transfer the result to the device with adb", "",
			"For use with your own legal copy only. Do not share the prepared files.");

	public static int run(final String[] args) {
		boolean onlyCli = true;
		for (final String arg : args) {
			onlyCli &= "--cli".equals(arg);
		}
		if (!onlyCli) {
			return runSafely(args);
		}
		System.out.println(AppInfo.NAME + " " + AppInfo.fullVersion());
		System.out.println("No options given, so this only shows what would be packed and writes nothing.");
		System.out.println("Run it from a command prompt with --help to see all options.");
		System.out.println();
		final int code = runSafely(new String[] { "--dry-run" });
		System.out.println();
		System.out.println("Press Enter to close.");
		try {
			System.in.read();
		} catch (final IOException e) {
			return code;
		}
		return code;
	}

	private static int runSafely(final String[] args) {
		try {
			return runWith(args);
		} catch (final RuntimeException | Error e) {
			final AppLog log = AppLog.open(false);
			log.error("unexpected error", e);
			System.err.println("Unexpected error: " + e);
			if (log.getFile() != null) {
				System.err.println("Details are in " + log.getFile());
			}
			return 9;
		}
	}

	private static int runWith(final String[] args) {
		Path install = null;
		Path out = null;
		boolean reforged = false;
		boolean cinematics = false;
		boolean dryRun = false;
		boolean send = false;
		boolean allowMissing = false;
		try {
			for (int i = 0; i < args.length; i++) {
				switch (args[i]) {
				case "--cli":
					break;
				case "--install":
					install = Paths.get(args[++i]);
					break;
				case "--out":
					out = Paths.get(args[++i]);
					break;
				case "--reforged":
					reforged = true;
					break;
				case "--cinematics":
				case "--movies":
					cinematics = true;
					break;
				case "--dry-run":
					dryRun = true;
					break;
				case "--send":
					send = true;
					break;
				case "--allow-missing":
					allowMissing = true;
					break;
				case "--help":
				case "-h":
					System.out.println(USAGE);
					return 0;
				default:
					System.err.println("Unknown option: " + args[i]);
					System.err.println(USAGE);
					return 2;
				}
			}
		} catch (final ArrayIndexOutOfBoundsException | IllegalArgumentException e) {
			System.err.println(USAGE);
			return 2;
		}

		final AppLog log = AppLog.open(true);
		final Settings settings = Settings.load();
		final PackOptions options = new PackOptions(PackOptions.Content.FULL_CLASSIC, cinematics,
				EnumSet.noneOf(GraphicsSet.class), false);
		try {
			final Path folder = install != null ? GameInstall.resolve(install)
					: GameInstall.locate(settings.getInstallFolder());
			if (folder == null) {
				System.err.println("No game install was found. Use --install <folder>.");
				return 3;
			}
			log.info("install " + folder);
			try (Analysis analysis = Analysis.open(folder)) {
				log.info("game version " + analysis.getVersion() + " · language " + analysis.getLocale());
				for (final String line : analysis.describeUnreadableNames()) {
					log.info(line);
				}
				final Path outputFolder = out != null ? out : GameInstall.defaultOutputFolder();
				final Path result;
				if (reforged) {
					if (!StorageCopy.isSupported(analysis)) {
						log.info("Reforged / DE needs Warcraft III 1.31 or newer; this is " + analysis.getVersion()
								+ ". Make the Classic ZIP instead (leave out --reforged).");
						return 5;
					}
					final StorageCopy.Plan plan = StorageCopy.plan(folder);
					log.info("Reforged / DE: " + Sizes.count(plan.getFileCount()) + " files, "
							+ Sizes.format(plan.getTotalBytes()) + " to " + StorageCopy.target(outputFolder));
					if (dryRun) {
						log.info("dry run, nothing written");
						return 0;
					}
					final Progress progress = new Progress(plan.getTotalBytes(), plan.getFileCount(), false);
					final Thread reporter = startReporter(progress);
					try {
						result = StorageCopy.copy(plan, outputFolder, progress, log);
					} finally {
						reporter.interrupt();
					}
					log.info("ready: " + result + ", every file read back and checked");
					log.info("Copy the whole folder into the device's Download folder. In Warsmash, on Setting up "
							+ "Warcraft III, tap Choose folder and pick it.");
				} else {
					final List<PackPlan> plans = analysis.plans(options);
					long bytes = 0;
					int files = 0;
					for (final PackPlan plan : plans) {
						if (dryRun) {
							for (final String line : PlanReport.lines(plan)) {
								log.info(line);
							}
						} else {
							log.info(plan.getPackageName() + ": " + Sizes.count(plan.getFileCount()) + " files, "
									+ Sizes.format(plan.getTotalBytes())
									+ (plan.getSkipped().isEmpty() ? ""
											: ", " + plan.getSkipped().size() + " listed files not on this install"));
						}
						bytes += plan.getTotalBytes();
						files += plan.getFileCount();
					}
					if (dryRun) {
						log.info(analysis.getStorage().calibrate(plans.get(0).sampleForBlockCheck()).describe());
						log.info("dry run, nothing written");
						return 0;
					}
					final Progress progress = new Progress(bytes, files, false);
					final Thread reporter = startReporter(progress);
					final Packer.Outcome outcome;
					try {
						outcome = Packer.run(folder, analysis.getStorage(), plans, outputFolder, options, progress,
								log, allowMissing);
					} finally {
						reporter.interrupt();
					}
					if (!outcome.isSuccess()) {
						log.info(outcome.getFailures().size() + " files could not be read. The ZIP was not made. "
								+ "Run again with --allow-missing to make it without them.");
						return 4;
					}
					if (!outcome.getLeftOut().isEmpty()) {
						log.info(outcome.getLeftOut().size() + " files were left out; they are listed in the manifest");
					}
					result = outcome.getPackages().get(0);
					log.info("ready: " + Sizes.count(outcome.getFileCount()) + " files, "
							+ Sizes.format(outcome.getByteCount()) + ", every file checked");
					log.info("  " + result);
					log.info("Copy the ZIP into the device's Download folder. In Warsmash, on Setting up Warcraft III, "
							+ "tap Import file and pick it; no need to unpack it.");
				}
				settings.setInstallFolder(folder);
				settings.save();
				if (send) {
					return send(result, log);
				}
				return 0;
			}
		} catch (final PackException e) {
			log.info(e.getMessage());
			return 5;
		} catch (final PackCancelledException e) {
			log.info("cancelled");
			return 6;
		} catch (final IOException e) {
			log.error("could not write the game files: " + e.getMessage(), e);
			return 7;
		}
	}

	private static int send(final Path packageFile, final AppLog log) {
		final Adb adb = Adb.find();
		if (adb == null) {
			log.info("adb was not found. Copy the files by USB instead.");
			return 8;
		}
		try {
			final List<Adb.Device> ready = adb.devices().stream().filter(Adb.Device::isReady)
					.collect(java.util.stream.Collectors.toList());
			if (ready.size() != 1) {
				log.info(ready.isEmpty() ? "No authorised Android device is connected." : "More than one device is connected.");
				return 8;
			}
			log.info(Adb.pushCommand(packageFile) + " → " + ready.get(0).getName());
			adb.push(ready.get(0), packageFile, bytes -> {
			});
			log.info("transferred to the device's Download folder.");
			return 0;
		} catch (final IOException e) {
			log.info("adb: " + e.getMessage());
			return 8;
		}
	}

	private static Thread startReporter(final Progress progress) {
		final Thread thread = new Thread(() -> {
			try {
				while (!Thread.currentThread().isInterrupted()) {
					Thread.sleep(2000);
					System.out.printf(Locale.ROOT, "  %3.0f%%  %s files  %s%n", progress.getFraction() * 100,
							Sizes.count(progress.getCopiedFiles()), progress.getPhase());
				}
			} catch (final InterruptedException e) {
			}
		}, "progress");
		thread.setDaemon(true);
		thread.start();
		return thread;
	}
}
