# ZeroShift Launcher

Dark desktop launcher for the Minecraft 26.2 Fabric client. The window title is ZeroShift Launcher. This folder sits next to the Gradle project and outside `src/`, so Gradle does not compile it. Nothing here runs until you start it. The mod id is still `mypvpclient`.

## Open the app

Double-click `MyPvPClient.app` in the project folder, or open MyPvPClient from Launchpad. The same bundle is linked at `~/Applications/MyPvPClient.app`. The app file name is unchanged. Opening it shows ZeroShift Launcher. It does not start Minecraft until you press Launch.

The app is a small signed program that runs `launcher/launcher.py` from this repo. Your Microsoft session stays in `launcher/launcher_config.json`. It is not a frozen copy, so edits to `launcher.py` apply the next time you open the app. Rebuild the bundle, after changing `launcher/macos/`, with:

```
launcher/macos/build.sh
```

`python3 launcher.py` from this folder still works.

## Setup

From this folder, when you are ready:

```
python3 -m pip install -r requirements.txt
```

Then open MyPvPClient.app. The script form is:

```
python3 launcher.py
```

Minecraft 26.2 needs Java 25. On this Mac that JDK is `/opt/homebrew/opt/openjdk@25`. The Build and Launch buttons use it when that path exists.

The Build button runs `./gradlew build` in the parent project. `gradle/wrapper/gradle-wrapper.properties` pins Gradle 9.8.2, but the wrapper scripts and `gradle-wrapper.jar` are not in the tree yet. Generate them once from the project folder before the first build:

```
gradle wrapper
```

Then use the button. Do not expect this folder to compile the mod by itself.

## What the window does

The window is a dark client launcher on `#121318`, with rounded cards and an accent color you can change from the sidebar or Settings.

- **Play** is the launch page. The version menu is the pinned Fabric `0.20.1` profile for Minecraft 26.2. The status line and bar follow Fabric API downloads, profile installs, and GitHub downloads. **LAUNCH** starts the game. **Build & Install Mod** runs `./gradlew build` in the parent project only after you click it, copies the newest jar from `../build/libs/` into `~/Library/Application Support/minecraft/mods/`, skips `-sources` and `-javadoc` jars, and deletes older `mypvpclient-*.jar` files there.
- **Quick join** is optional. Title screen is the default and does not add a server to the launch command. A selected card passes that host with `--server` and, when you included a port, `--port`.
- **Mods** pins Fabric API and ZeroShift. The launcher downloads Fabric API `0.161.0+26.2` into `mods/` when it is missing, and moves a disabled copy of either built-in jar back into `mods/`. Switches move extra jars between `mods/` and `mods/disabled_mods/`. **Check** uses the GitHub Releases API URL. Leave it blank until you have one. A newer `.jar` on that release is downloaded into `mods/`.
- **Settings** keeps the 2–12 GB slider. Launch still passes `-Xmx` from that slider, then appends any extra JVM arguments. A second `-Xmx` in the extra box is ignored. Resolution stays on Default, or passes `--width` and `--height`.
- **Accounts** can sign in with Microsoft. Press **Sign in with Microsoft**, approve the code at microsoft.com/link, then press **Launch**. That session is what online servers accept. Until then, launch uses the offline profile AdAstra2030, and an online server answers with Invalid session. The launcher does not ask for a password. **Sign out** forgets the saved session. Open official launcher still starts the Minecraft app.

The slider, releases URL, accent, JVM arguments, resolution, and quick-join servers are saved in `launcher/launcher_config.json`.
