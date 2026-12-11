# ZeroShift Launcher

Dark desktop launcher for the Minecraft 26.2 Fabric client. The window title is ZeroShift Launcher. This folder sits next to the Gradle project and outside `src/`, so Gradle does not compile it. Nothing here runs until you start it. The mod id is still `mypvpclient`.

## Open the app

The same `launcher.py` window runs on Windows, macOS, and Linux. It does not start Minecraft until you press Launch.

- **macOS:** double-click `MyPvPClient.app` in the project folder, or open MyPvPClient from Launchpad. The same bundle is linked at `~/Applications/MyPvPClient.app`. The app file name is unchanged. It is a small signed program that runs `launcher/launcher.py` from this repo. Edits to `launcher.py` apply the next time you open the app. Rebuild the bundle, after changing `launcher/macos/`, with `launcher/macos/build.sh`.
- **Windows:** double-click `launcher/ZeroShift.bat`.
- **Linux:** from this folder run `./zeroshift.sh`.

Your Microsoft session stays in `launcher/launcher_config.json`.

`python3 launcher.py` from this folder works on all three. On Windows, `py -3 launcher.py` works too.

## Setup

From this folder, when you are ready:

```
python3 -m pip install -r requirements.txt
```

Then start the launcher the way your system expects, above.

Minecraft 26.2 needs Java 25 or newer. Build and Launch use the first one they find: `JAVA_HOME`, Homebrew `openjdk@25` on macOS, a JDK under `/usr/lib/jvm` or SDKMAN on Linux, Adoptium / Microsoft / Corretto / Oracle under Program Files on Windows, then `java` on `PATH` when that binary is 25 or newer.

The Build button runs the Gradle wrapper in the parent project: `gradlew` on macOS and Linux, `gradlew.bat` on Windows. Do not expect this folder to compile the mod by itself.

## What the window does

The window is a dark client launcher on `#121318`, with rounded cards and an accent color you can change from the sidebar or Settings.

- **Play** is the launch page. The version menu is the pinned Fabric `0.20.1` profile for Minecraft 26.2 or 26.3. The edition menu is Lite, PvP, Full, or Donut. **LAUNCH** copies only that edition into `mods/` and removes any other ZeroShift jar from `mods/` and `mods/disabled_mods/`, then starts the game. The status line and bar follow Fabric API downloads, profile installs, and GitHub downloads. **Build & Install Mod** runs the Gradle wrapper in the parent project only after you click it (`gradlew` on macOS and Linux, `gradlew.bat` on Windows). A plain build produces the Full `mypvpclient-*.jar`. The launcher also copies any `zeroshift-26.2-*.jar` already in `../build/libs/` into `launcher/editions/`. It installs into `mods/` only when that build produced the edition selected on Play. The Minecraft folder is `~/Library/Application Support/minecraft` on macOS, `%APPDATA%\.minecraft` on Windows, and `~/.minecraft` on Linux.
- **Quick join** is optional. Title screen is the default and does not add a server to the launch command. A selected card passes that host with `--server` and, when you included a port, `--port`.
- **Mods** pins Fabric API and ZeroShift. The launcher downloads the Fabric API that matches the selected game version into `mods/` when it is missing, and moves a disabled copy of a built-in jar back into `mods/`. Switches move extra jars between `mods/` and `mods/disabled_mods/`. **Check** uses the GitHub Releases API URL. It downloads every ZeroShift jar on that release into `launcher/editions/` (Lite, PvP, Full, and Donut). A plain `mypvpclient-*.jar` counts as Full when the release has no `zeroshift-26.2-full.jar`. Missing edition files are downloaded even when the release tag matches the local mod version. A newer tag replaces the cached jars. Check does not put all four jars into `mods/`.
- **Settings** keeps the 2–12 GB slider. Launch still passes `-Xmx` from that slider, then appends any extra JVM arguments. A second `-Xmx` in the extra box is ignored. Resolution stays on Default, or passes `--width` and `--height`.
- **Accounts** can sign in with Microsoft. Press **Sign in with Microsoft**, approve the code at microsoft.com/link, then press **Launch**. That session is what online servers accept. Until then, launch uses the offline profile AdAstra2030, and an online server answers with Invalid session. The launcher does not ask for a password. **Sign out** forgets the saved session. Open official launcher still starts the Minecraft app.

The slider, releases URL, accent, JVM arguments, resolution, edition, and quick-join servers are saved in `launcher/launcher_config.json`.
