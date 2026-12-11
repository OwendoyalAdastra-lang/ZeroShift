# ZeroShift 26.2

ZeroShift is a free, client-side Fabric mod for Minecraft Java Edition 26.2. The same jar also loads on 26.3. It adds a click GUI, a HUD, and optional PvP modules. The mod id is `mypvpclient`.

This repository is open source under the MIT license for educational use and for people who want to read or modify the client. You are responsible for following the rules of any server you join and the Minecraft EULA. Features that a server forbids can get you banned there. The software is provided as-is, without warranty.

## Editions

All four editions are free. A module that an edition does not include cannot be turned on, and it does not tick. `./gradlew build` writes the Full edition.

| Edition | Build | Jar | Included modules |
| --- | --- | --- | --- |
| Lite | `./gradlew buildLite` | `build/libs/zeroshift-26.2-lite.jar` | Every Render module, plus AutoSprint, Zoom, Fullbright, Panic, and StaffDetector. FreeLook is reserved by name and is not a module yet. |
| PvP | `./gradlew buildPvp` | `build/libs/zeroshift-26.2-pvp.jar` | Every module except the Blatant category. |
| Full | `./gradlew build` or `./gradlew buildFull` | `build/libs/mypvpclient-1.0.0.jar` from `build`, and `build/libs/zeroshift-26.2-full.jar` from `buildFull` | Every module. |
| Donut | `./gradlew buildDonut` | `build/libs/zeroshift-26.2-donut.jar` | Render modules only. AutoBaseFinder starts on. It chats and draws signs, storage clusters, and dropped items in chunks that are already loaded, then walks toward a safe one with uneven, paused movement. It stops short, steps around walls, and will not mine. Chest bait and trap blocks (powder snow, dripstone, TNT, tripwires, pressure plates, lava) are marked and avoided. |

Run one edition task at a time. They share a single remapped jar, so `buildLite` and `buildPvp` in one command would stamp the same edition into both copies.

The HUD watermark reads `ZeroShift <game version> [Lite|PvP|Full|Donut]`.

## Requirements

- Minecraft Java Edition 26.2 or 26.3
- Java 25
- Fabric Loader 0.20.1
- Fabric API, installed as its own mod. Use `0.161.0+26.2` on 26.2. Do not nest Fabric API inside the ZeroShift jar.

## Build

From the project root:

```bash
./gradlew build
```

Java 25 has to be the `java` on your `PATH`. On a Mac with Homebrew, that is:

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@25"
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew build
```

`./gradlew build` writes `build/libs/mypvpclient-1.0.0.jar` and a sources jar. The mod jar is the one without `-sources` in the name. The checked-in edition file stays `FULL` after a plain build.

To build another edition, run one of these by itself:

```bash
./gradlew buildLite
./gradlew buildPvp
./gradlew buildFull
./gradlew buildDonut
```

## Install

1. Install Fabric Loader 0.20.1 for Minecraft 26.2 or 26.3.
2. Put Fabric API in the instance `mods` folder.
3. Copy `mypvpclient-1.0.0.jar`, or one `zeroshift-26.2-*.jar`, into that same `mods` folder.
4. Launch the Fabric profile.

The Gradle build does not copy the jar into `mods`.

## Layout

- `src/main/java/com/mypvpclient/` is the mod.
- `launcher/` is an optional desktop launcher. It is not compiled by Gradle. `launcher/launcher_config.json` holds the local Microsoft session and is not part of this source tree.
- `bedrock/` is a separate Early Access Bedrock resource pack. Package it with `bash bedrock/package_mcpack.sh` when you want `build/libs/ZeroShift-Bedrock-v0.1.mcpack`.

## License

MIT. See [LICENSE](LICENSE).
