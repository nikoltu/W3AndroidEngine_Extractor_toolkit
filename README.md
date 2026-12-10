<div align="center">

<img src="docs/banner.png" alt="Reforged Extractor toolkit: prepares the files of your own Warcraft III for the Warsmash engine on Android" width="100%">

[![Release](https://img.shields.io/github/v/release/nikoltu/W3AndroidEngine_Extractor_toolkit?label=release&color=e8c76a)](https://github.com/nikoltu/W3AndroidEngine_Extractor_toolkit/releases/latest)
[![Build](https://github.com/nikoltu/W3AndroidEngine_Extractor_toolkit/actions/workflows/build.yml/badge.svg)](https://github.com/nikoltu/W3AndroidEngine_Extractor_toolkit/actions/workflows/build.yml)
![Windows](https://img.shields.io/badge/Windows-10%20%7C%2011-14239a)
![macOS](https://img.shields.io/badge/macOS-Apple%20Silicon-14239a)
![Linux](https://img.shields.io/badge/Linux-x64-14239a)
[![License](https://img.shields.io/badge/license-AGPL--3.0-73590a)](LICENSE)

<img src="docs/ready.png" alt="Prepare game files: the game install was found; choose Classic or Reforged / DE" width="48%">&nbsp;
<img src="docs/done.png" alt="Done: where the files are, the four steps to the device and Transfer to device" width="48%">

</div>

---

## What it does

The Warsmash engine on Android needs the game files of your own Warcraft III. This tool prepares them on your PC in
one of two ways. You pick one; there is nothing else to set.

| Choice | What you get | For |
| --- | --- | --- |
| **Classic** | `w3-data-classic.zip`: the original Warcraft III files (melee, campaigns, sound, music, interface, maps) in one checked ZIP, about 1–2 GB. Tick **Cinematics** to add the campaign movies (about 1 GB more). | Every supported version, old MPQ games included. The launcher unpacks the ZIP into its own folder. |
| **Reforged / DE** | A `Warcraft III` folder: a copy of the game's own storage (`.build.info` and `Data`) with every graphics set, Classic, Definitive Edition (DE) and Reforged (HD), about 34 GB for 3.0.1. | Games of 1.31 and newer. The launcher reads the folder in place, as it would read the installed game. |

When a device is connected with USB debugging, **Transfer to device** sends the result into its Download folder
over ADB.

```mermaid
flowchart LR
    A["Your game install<br/>(read only)"] --> B["Reforged Extractor toolkit"]
    B -- "Classic" --> C["w3-data-classic.zip"]
    B -- "Reforged / DE" --> D["Warcraft III/<br/>(the game's storage)"]
    C -- "USB or Transfer to device" --> E["Android device<br/>Download folder"]
    D -- "USB or Transfer to device" --> E
    E -- "Import file (ZIP)<br/>Choose folder (Reforged / DE)" --> F["Warsmash launcher"]
```

| | |
| --- | --- |
| **Reads only** | Your game install is never changed. Encrypted Reforged data is never decoded, and game files are copied as they are. |
| **Checked** | Every file is checked against the install while it is read, and the result is read back and checked before you get it. If the game updates during the run, the result is thrown away. |
| **Offline** | No internet connection, no updates, no telemetry. ADB is used only when you press Transfer to device. |
| **No installer** | Unpack and run. |

## Supported versions

| Game version | Storage | Classic | Reforged / DE | Tried with |
| --- | --- | :---: | :---: | --- |
| 1.00 – 1.29 | MPQ archives (`war3.mpq` and its siblings) | ✓ | – | 1.21a and 1.21b English, 1.27b Spanish and Traditional Chinese, 1.29 Simplified Chinese, 1.29.2 (played on desktop Warsmash) |
| 1.30 | CASC, old layout | ✓ | – | 1.30.4 |
| 1.31 | CASC | ✓ | ✓ | 1.31.1 |
| 1.32 – 2.x | CASC (Reforged) | ✓ | ✓ | Not yet tried with this version |
| 3.0 | CASC (Reforged) | ✓ | ✓ | 3.0.1 |

- **The Frozen Throne is required.** A game with Reign of Chaos only is reported, and the Warsmash launcher can't use it.
- **Reforged / DE needs 1.31 or newer.** Older games keep their files in a way the launcher does not read in place;
  for them the tool offers Classic, which has everything they have.
- The game language is the one your install has downloaded. Text and speech of other languages are not included.

## How to use

### 1. Download

Get the file for your system from the [latest release](https://github.com/nikoltu/W3AndroidEngine_Extractor_toolkit/releases/latest):

| System | File | Start |
| --- | --- | --- |
| Windows 10 / 11, 64-bit | `Reforged-Extractor-<version>-windows-x64.zip` | `Reforged-Extractor.exe` |
| macOS, Apple Silicon | `Reforged-Extractor-<version>-macos-arm64.zip` | `Reforged-Extractor.app` |
| Linux, x64 | `Reforged-Extractor-<version>-linux-x64.tar.gz` | `Reforged-Extractor/bin/Reforged-Extractor` |
| Any system with Java 17+ | `reforged-extractor-<version>-all.jar` | `java -jar reforged-extractor-<version>-all.jar` |

Unpack it anywhere and start it. The Windows, macOS and Linux packages include their own Java; the `.jar` needs
Java 17 or newer installed.

<details>
<summary><b>First start: Windows, macOS and Linux warnings</b></summary>

- **Windows:** if you see "Windows protected your PC", check that the file came from this project's Releases
  page, then choose **More info** → **Run anyway**.
- **macOS:** the app is not notarized. Right-click `Reforged-Extractor.app` → **Open** → **Open**. Or, in Terminal:
  `xattr -dr com.apple.quarantine Reforged-Extractor.app`
- **Linux:** `tar -xzf Reforged-Extractor-<version>-linux-x64.tar.gz && ./Reforged-Extractor/bin/Reforged-Extractor`

</details>

### 2. Prepare the game files

1. **Game install folder.** The tool finds the game by itself: the usual folders on Windows, `/Applications` on
   macOS, and Wine, Lutris, Bottles, Steam and CrossOver folders on Linux and macOS. If it doesn't, press
   **Choose…** once and pick the game's folder: the one with `Data` and `.build.info`, or for an old game the one
   with `war3.mpq`. The chips under the folder show the version, the storage and the language it found.
2. **Choose Classic or Reforged / DE.** Each shows its size. Reforged / DE is greyed out, with the reason, for a
   game older than 1.31. For Classic, tick **Cinematics** if you want the campaign movies.
3. **Save to.** Your **Downloads** folder by default; **Change…** picks another. The line below shows the number
   of files, the size, the time it takes and the free space.
4. Press **Prepare game files**. Classic takes a minute or two; Reforged / DE about 10–20 minutes for 34 GB.
   **Cancel** stops and deletes what was written so far.

<img src="docs/reforged.png" alt="Reforged / DE chosen: the game's own storage, 33.14 GB, saved as the Warcraft III folder" width="48%">&nbsp;
<img src="docs/working.png" alt="Preparing: progress, files, size, speed and the three checks" width="48%">

### 3. Put it on the Android device

<img src="docs/done-reforged.png" alt="Done for Reforged / DE: the folder, the four steps and Transfer to device" width="60%">

**Transfer to device** (ADB). If `adb` is installed and one device is connected with USB debugging allowed, the
done screen shows it. Press **Transfer to device**: the ZIP or the whole folder goes into the device's
**Download** folder, and every file's size is checked on the device. Without ADB, copy by USB cable: connect the
device, choose **File transfer** on it, and copy the ZIP or the `Warcraft III` folder into **Download**.

Then, in Warsmash on the device, the **Setting up Warcraft III** screen (it opens on first start; later, hold the
app icon and choose **Game data**):

| Classic | Reforged / DE |
| --- | --- |
| Tap **Import file** and pick `w3-data-classic.zip` in Download. The launcher unpacks and checks it in its own folder; it needs about as much free space as the ZIP. When it is done, you can delete the ZIP. | Tap **Choose folder**, pick **Download › Warcraft III**, and allow access when Android asks (**All files access**). Tap **Continue**. The game reads this folder in place, so keep it on the device. |

> [!IMPORTANT]
> **Don't unpack the ZIP and don't change the folder.** The launcher unpacks and checks the ZIP itself, and one file
> copies much faster than thousands. The `Warcraft III` folder is the game's own storage: renaming or leaving out a
> file makes it unreadable.

> [!TIP]
> After a game update, prepare the files again and put them on the device the same way. A new Classic import
> replaces the old data only when it is complete.

## Problems

| Message | What to do |
| --- | --- |
| This folder has neither .build.info nor war3.mpq | Pick the folder that contains `Data` and `.build.info`, or an old game's folder that contains `war3.mpq`. |
| This folder has MPQ files but no war3.mpq | Pick the old game's main folder, the one with `war3.mpq`. |
| Reforged / DE is greyed out | The game is older than 1.31. Prepare Classic. |
| Files could not be read | Let the game launcher finish updating, or run its Scan and Repair, then try again. |
| The game was updated while packing | Let the update finish, then press **Try again**. |
| Not enough space | Choose another place with **Change…**, or free some space. |
| There is already a folder named "Warcraft III" here | That folder was not made by this tool, so it is left alone. Pick another place, or move it away. A folder the tool made earlier is replaced. |
| No Android device found / Allow USB debugging | Turn on USB debugging on the device, connect it, accept the prompt on the device, then press **Check again**. |
| The device did not accept the files | Check the cable, unlock the device and transfer again, or copy by USB. |
| Warsmash: the ZIP is not a game data package, or is damaged | Copy it to the device again and import it again. |
| Warsmash: files placed here by another app or a computer | Put the files in **Download**, not in the app's own folder, and choose them there. |

**Log folder** in the tool opens the logs. Your user folder shows as `~` in them, so a log can be shared for help.
Settings and logs are kept in `Reforged-Extractor` in your user's application data folder. Next to each ZIP the tool
writes a `.manifest.json` with every file's size and checksums; it stays on the PC.

<details>
<summary><b>Command line</b></summary>

`Reforged-Extractor-cli` (next to the app) does the same without a window:

```
Reforged-Extractor-cli [--install <folder>] [--out <folder>] [--reforged] [--cinematics]
                       [--dry-run] [--allow-missing] [--send]
```

| Option | What it does |
| --- | --- |
| `--install <folder>` | The game's folder. Found by itself when left out. |
| `--out <folder>` | Where the files go. Downloads when left out. |
| `--reforged` | Reforged / DE: copy the game's storage (1.31 and newer) instead of making the Classic ZIP. |
| `--cinematics` | Classic: include the campaign movies. |
| `--dry-run` | Show what would be prepared, write nothing. |
| `--allow-missing` | Classic: make the ZIP even if some files can't be read; they are listed in the manifest. |
| `--send` | Afterwards, transfer the result into the device's Download folder with ADB. |

With the jar: `java -jar reforged-extractor-<version>-all.jar --cli …`

</details>

<details>
<summary><b>What the Classic ZIP holds</b></summary>

| Part | Size (3.0.1, English) | Why |
| --- | --- | --- |
| Classic game data: units, doodads, interface, sound, music, maps, scripts, campaigns and their spoken lines | ~1.65 GB | The game itself. |
| `_de.w3mod/`: the files Classic graphics take from the DE set, with the textures those models name | ~0.37 GB | Classic data names them, and the Classic files don't have them. |
| `_hd.w3mod/ui/`: the Reforged cinematic portrait frame | tiny | The Reforged look of cinematics. |
| `webui/`: menu and campaign scenes, Reforged interface art, portraits, loading screens, profile and lobby art | ~0.28 GB | The launcher's animated backgrounds and its Reforged look. |
| `movies/` *(Cinematics)* | ~1.0 GB | Campaign opening and ending movies, with sound and captions. |
| `w3-package.txt`, `w3-package-files.txt` | tiny | Written last: the tool, the game version, the language and every file with its checksum. |

It leaves out what Warsmash does not read: the Battle.net web client, Reforged shaders and particle effects, the
Reforged campaigns and their in-engine cinematics, and the fonts of languages you don't use. An old MPQ game has
no Reforged files, so its ZIP holds the game data and its maps only.

</details>

<details>
<summary><b>Building from source</b></summary>

Needs JDK 17 or newer.

```
./gradlew test          # unit tests on synthetic storage, no game files
./gradlew run           # start the window
./gradlew distArchive   # app image + archive for this OS in build/distributions
./gradlew allJar        # one jar for any OS
./gradlew screenshots   # renders every screen and the banner with sample data into build/screens
```

The app image is a trimmed `jlink` runtime with a standard `jpackage` launcher: no installer and no
self-extracting step. Pushing a `v*` tag builds Windows, macOS and Linux packages and publishes a release.

The reading and packing is the `w3-packer` library in `packer/`, which the Warsmash launcher also uses on the
device: `com.github.nikoltu:W3AndroidEngine_Extractor_toolkit:w3-packer-<version>` through JitPack.

</details>

## LEGAL

> [!CAUTION]
> **For use with your own legal copy only. Do not share the prepared files.**

- This is an unofficial fan project. It is not affiliated with, endorsed or supported by Blizzard Entertainment.
- Warcraft, Warcraft III: Reforged and Blizzard are trademarks of Blizzard Entertainment, Inc. They are named here
  only to say which game install the tool reads.
- This repository and its releases contain code only, no game files. The tool reads a local install and does not
  download anything from any server.
- The tool does not bypass any protection: encrypted Reforged data is never decoded, and the code holds no keys.
  The old MPQ archives are read the way every MPQ reader does, including the format's standard table scrambling.
- Licensed under [AGPL-3.0](LICENSE). The CASC reader in `com.nikoltu.w3packer.hiveworkshop` (moved from
  `com.hiveworkshop`, so that it never clashes with the engine's own copy) and the MPQ reader in
  `com.nikoltu.w3prep.mpq` come from the
  [Warsmash](https://github.com/Retera/WarsmashModEngine) engine by Retera and contributors, under the same licence.
