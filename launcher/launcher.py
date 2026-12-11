#!/usr/bin/env python3
"""Desktop launcher for the ZeroShift Fabric mod. Does not build or install on startup.

Workers only queue log lines and UI callbacks. The main-thread poller is the only
code that touches Tk widgets.
"""

import hashlib
import json
import math
import os
import queue
import re
import shlex
import shutil
import subprocess
import sys
import threading
import time
import tkinter as tk
import uuid
import webbrowser
from pathlib import Path
from typing import NamedTuple

try:
    import customtkinter as ctk
    import minecraft_launcher_lib
    import requests

    import microsoft_login
except ModuleNotFoundError as error:
    print(f"Missing Python package: {error.name}")
    print("Install the launcher dependencies yourself when you are ready:")
    print("  python3 -m pip install -r requirements.txt")
    sys.exit(1)

PROJECT = Path(__file__).resolve().parent.parent
LIBS = PROJECT / "build" / "libs"
CONFIG_PATH = Path(__file__).resolve().parent / "launcher_config.json"
LOADER_VERSION = "0.20.1"
# Releases that share this client's Gui screen API, mixin targets, and Fabric events.
# 26.1 keeps screens on Minecraft.screen. 26.4 is still a snapshot.
GAME_VERSIONS = {
    "26.2": "0.161.0+26.2",
    "26.3": "0.167.0+26.3",
}
DEFAULT_MC_VERSION = "26.2"


def version_label(mc_version: str) -> str:
    return f"Fabric {LOADER_VERSION}  ·  {mc_version}"


def fabric_api_filename(api_version: str) -> str:
    return f"fabric-api-{api_version}.jar"


def fabric_api_url(api_version: str) -> str:
    jar = fabric_api_filename(api_version)
    return (
        "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/"
        + api_version.replace("+", "%2B")
        + "/"
        + jar.replace("+", "%2B")
    )
BG = "#0E1014"
SIDEBAR = "#13151C"
CARD = "#191C26"
GLASS = "#313648"
RAISED = "#222633"
HOVER = "#2C3144"
TEXT = "#F5F7FB"
MUTED = "#8B93A7"
AMBER = "#E6B35A"
AMBER_INK = "#2A2108"
DEFAULT_ACCENT = "#3DDC97"
ACCENT_PRESETS = (
    ("#3DDC97", "Mint"),
    ("#5B8CFF", "Lunar"),
    ("#C084FC", "Feather"),
    ("#FF7A59", "Ember"),
    ("#7EE0FF", "Ice"),
)
NAV_ITEMS = (
    ("play", "▶", "Play"),
    ("mods", "▣", "Mods"),
    ("settings", "⚙", "Settings"),
    ("accounts", "☺", "Accounts"),
)
RESOLUTIONS = ("Default", "1280×720", "1600×900", "1920×1080", "2560×1440", "Custom")
GITHUB_HEADERS = {
    "Accept": "application/vnd.github+json",
    "User-Agent": "mypvpclient-launcher",
}
DEFAULT_ACCOUNT_NAME = "AdAstra2030"
EDITIONS = ("Lite", "PvP", "Full", "Donut")
EDITION_JARS = {
    "Lite": "zeroshift-26.2-lite.jar",
    "PvP": "zeroshift-26.2-pvp.jar",
    "Full": "zeroshift-26.2-full.jar",
    "Donut": "zeroshift-26.2-donut.jar",
}
EDITION_CACHE = Path(__file__).resolve().parent / "editions"


class LaunchIdentity(NamedTuple):
    name: str
    uuid: str
    token: str
    xuid: str
    client_id: str


def session_stale(profile: dict) -> bool:
    try:
        obtained = float(profile.get("obtained_at") or 0)
        expires = float(profile.get("expires_in") or 0)
    except (TypeError, ValueError):
        return True
    return time.time() >= obtained + max(expires, 0) - 300


def fill_session_placeholders(command: list[str], client_id: str, xuid: str) -> list[str]:
    """26.2 leaves ${clientid} and ${auth_xuid} in the game args. A literal value makes the client report an invalid session."""
    filled = []
    for part in command:
        filled.append(part.replace("${clientid}", client_id).replace("${auth_xuid}", xuid or "0"))
    return filled


def minecraft_directory() -> Path:
    try:
        return Path(minecraft_launcher_lib.utils.get_minecraft_directory())
    except Exception:
        if os.name == "nt":
            appdata = os.environ.get("APPDATA")
            if appdata:
                return Path(appdata) / ".minecraft"
            return Path.home() / "AppData" / "Roaming" / ".minecraft"
        if sys.platform == "darwin":
            return Path.home() / "Library" / "Application Support" / "minecraft"
        return Path.home() / ".minecraft"


def java_executable_name() -> str:
    return "java.exe" if os.name == "nt" else "java"


def java_binary(home: Path) -> Path:
    return home / "bin" / java_executable_name()


def _java_major(binary: Path) -> int | None:
    try:
        completed = subprocess.run(
            [str(binary), "-version"],
            capture_output=True,
            text=True,
            timeout=8,
        )
    except (OSError, subprocess.TimeoutExpired):
        return None
    match = re.search(r'version "(\d+)', (completed.stderr or "") + (completed.stdout or ""))
    if not match:
        return None
    return int(match.group(1))


def _home_if_java25(home: Path) -> Path | None:
    binary = java_binary(home)
    if not binary.is_file():
        return None
    major = _java_major(binary)
    if major is None or major < 25:
        return None
    return home


def _prefer_java25(paths: list[Path]) -> list[Path]:
    return sorted(paths, key=lambda path: ("25" not in path.name, path.name))


def _jdk_bundle_homes(root: Path) -> list[Path]:
    if not root.is_dir():
        return []
    homes = [bundle / "Contents" / "Home" for bundle in root.glob("*.jdk") if bundle.is_dir()]
    return _prefer_java25(homes)


def _windows_jdk_homes() -> list[Path]:
    roots: list[Path] = []
    for key in ("ProgramFiles", "ProgramFiles(x86)"):
        value = os.environ.get(key)
        if value:
            roots.append(Path(value))
    local = os.environ.get("LOCALAPPDATA")
    if local:
        roots.append(Path(local) / "Programs")
    patterns = (
        "Java/jdk-25*",
        "Eclipse Adoptium/jdk-25*",
        "Microsoft/jdk-25*",
        "Amazon Corretto/jdk25*",
        "Java/jdk-2*",
        "Eclipse Adoptium/jdk-2*",
        "Microsoft/jdk-2*",
        "Amazon Corretto/jdk2*",
    )
    homes: list[Path] = []
    for root in roots:
        for pattern in patterns:
            if root.is_dir():
                homes.extend(path for path in root.glob(pattern) if path.is_dir())
    return _prefer_java25(homes)


def _linux_jdk_homes() -> list[Path]:
    named = [
        Path("/usr/lib/jvm/java-25-openjdk"),
        Path("/usr/lib/jvm/java-25-openjdk-amd64"),
        Path("/usr/lib/jvm/java-25-openjdk-arm64"),
        Path("/usr/lib/jvm/jdk-25"),
        Path("/usr/lib/jvm/java-25"),
        Path("/usr/lib/jvm/temurin-25-jdk"),
        Path.home() / ".sdkman" / "candidates" / "java" / "current",
    ]
    jvm = Path("/usr/lib/jvm")
    if jvm.is_dir():
        named.extend(child for child in jvm.iterdir() if child.is_dir())
    return _prefer_java25(named)


def java_candidates() -> list[Path]:
    homes: list[Path] = []
    env_home = os.environ.get("JAVA_HOME")
    if env_home:
        homes.append(Path(env_home))
    if sys.platform == "darwin":
        homes.extend(
            [
                Path("/opt/homebrew/opt/openjdk@25"),
                Path("/usr/local/opt/openjdk@25"),
                Path("/opt/homebrew/opt/openjdk"),
                Path("/usr/local/opt/openjdk"),
            ]
        )
        homes.extend(_jdk_bundle_homes(Path("/Library/Java/JavaVirtualMachines")))
        homes.extend(_jdk_bundle_homes(Path.home() / "Library" / "Java" / "JavaVirtualMachines"))
    elif os.name == "nt":
        homes.extend(_windows_jdk_homes())
    else:
        homes.extend(_linux_jdk_homes())
    return homes


def _java_on_path() -> Path | None:
    found = shutil.which("java.exe" if os.name == "nt" else "java")
    if not found:
        return None
    binary = Path(found).resolve()
    # macOS ships a stub here that opens an install dialog when no JDK is present.
    if sys.platform == "darwin" and str(binary) == "/usr/bin/java":
        return None
    return _home_if_java25(binary.parent.parent)


def java_home() -> Path | None:
    seen: set[str] = set()
    for candidate in java_candidates():
        key = str(candidate)
        if key in seen:
            continue
        seen.add(key)
        found = _home_if_java25(candidate)
        if found is not None:
            return found
    return _java_on_path()


def gradle_invocation() -> tuple[list[str] | str, bool] | None:
    """Build command for this operating system. The bool is subprocess shell=."""
    if os.name == "nt":
        if not (PROJECT / "gradlew.bat").is_file():
            return None
        return ("gradlew.bat build --no-daemon", True)
    script = PROJECT / "gradlew"
    if not script.is_file():
        return None
    if os.access(script, os.X_OK):
        return ([str(script), "build", "--no-daemon"], False)
    return (["/bin/sh", str(script), "build", "--no-daemon"], False)


def open_official_minecraft() -> str | None:
    """Start the official Minecraft launcher. Returns a message when it cannot."""
    try:
        if sys.platform == "darwin":
            subprocess.Popen(["open", "-a", "Minecraft"])
            return None
        if os.name == "nt":
            local = Path(os.environ.get("LOCALAPPDATA", str(Path.home() / "AppData" / "Local")))
            program = Path(os.environ.get("ProgramFiles", r"C:\Program Files"))
            candidates = (
                local / "Programs" / "minecraft-launcher" / "Minecraft Launcher.exe",
                local / "Programs" / "Minecraft Launcher" / "MinecraftLauncher.exe",
                program / "Minecraft Launcher" / "MinecraftLauncher.exe",
            )
            for path in candidates:
                if path.is_file():
                    subprocess.Popen([str(path)])
                    return None
            return "The official Minecraft launcher was not found. Install it from minecraft.net."
        found = shutil.which("minecraft-launcher")
        if found:
            subprocess.Popen([found])
            return None
        for path in (
            Path("/usr/bin/minecraft-launcher"),
            Path("/opt/minecraft-launcher/minecraft-launcher"),
            Path.home() / ".minecraft" / "launcher" / "minecraft-launcher",
        ):
            if path.is_file() and os.access(path, os.X_OK):
                subprocess.Popen([str(path)])
                return None
        if shutil.which("flatpak"):
            listed = subprocess.run(
                ["flatpak", "info", "com.mojang.Minecraft"],
                capture_output=True,
                text=True,
                timeout=8,
            )
            if listed.returncode == 0:
                subprocess.Popen(["flatpak", "run", "com.mojang.Minecraft"])
                return None
    except (OSError, subprocess.TimeoutExpired) as error:
        return f"The official Minecraft launcher could not be opened: {error}"
    return "The official Minecraft launcher was not found. Install it from minecraft.net."


def version_key(text: str) -> tuple:
    match = re.search(r"(\d+(?:\.\d+)*)", text or "")
    if not match:
        return (0,)
    return tuple(int(part) for part in match.group(1).split("."))


def local_mod_version() -> str:
    properties = PROJECT / "gradle.properties"
    if properties.is_file():
        for line in properties.read_text(encoding="utf-8").splitlines():
            if line.startswith("mod_version="):
                return line.split("=", 1)[1].strip()
    return "0"


def format_uuid(raw: str) -> str:
    compact = raw.replace("-", "")
    if len(compact) != 32:
        return raw
    return f"{compact[0:8]}-{compact[8:12]}-{compact[12:16]}-{compact[16:20]}-{compact[20:32]}"


def offline_player_uuid(name: str) -> str:
    """Same UUID Minecraft uses for a player when the server is in offline mode."""
    digest = bytearray(hashlib.md5(f"OfflinePlayer:{name}".encode("utf-8")).digest())
    digest[6] = (digest[6] & 0x0F) | 0x30
    digest[8] = (digest[8] & 0x3F) | 0x80
    return str(uuid.UUID(bytes=bytes(digest)))


def read_session(mc_dir: Path):
    path = mc_dir / "launcher_accounts.json"
    if not path.is_file():
        return None
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return None
    accounts = data.get("accounts") or {}
    if not isinstance(accounts, dict) or not accounts:
        return None
    active = data.get("activeAccountLocalId")
    account = accounts.get(active) if active else None
    if not isinstance(account, dict):
        account = next(iter(accounts.values()))
    if not isinstance(account, dict):
        return None
    token = account.get("accessToken") or ""
    profile = account.get("minecraftProfile") or {}
    name = profile.get("name")
    uuid = profile.get("id")
    if not token or token == "0" or not name or not uuid:
        return None
    return str(name), format_uuid(str(uuid)), str(token)


def is_mod_jar(path: Path) -> bool:
    name = path.name.lower()
    return path.suffix.lower() == ".jar" and "sources" not in name and "javadoc" not in name


def edition_of_jar(name: str) -> str | None:
    """Lite, PvP, Full, or Donut when this file is a ZeroShift client jar."""
    lower = name.lower()
    if not lower.endswith(".jar") or "sources" in lower or "javadoc" in lower:
        return None
    for edition, filename in EDITION_JARS.items():
        if lower == filename:
            return edition
    if lower.startswith("mypvpclient"):
        return "Full"
    return None


def is_client_jar(name: str) -> bool:
    return edition_of_jar(name) is not None


def is_builtin_mod(name: str) -> bool:
    lower = name.lower()
    return "fabric-api" in lower or is_client_jar(name)


def select_edition_assets(assets, cached_names: set[str], remote_version: str, local_version: str) -> list[dict]:
    """Client jars to put in the edition cache.

    A newer release replaces cached jars. The same or an older release only fills files that are missing.
    When the release has zeroshift-26.2-full.jar, the plain mypvpclient jar is the same Full build and is skipped.
    """
    remote_newer = version_key(remote_version) > version_key(local_version)
    clients = []
    for asset in assets or []:
        if not isinstance(asset, dict):
            continue
        if edition_of_jar(str(asset.get("name") or "")) is None:
            continue
        clients.append(asset)
    has_dedicated_full = any(
        edition_of_jar(str(asset.get("name") or "")) == "Full"
        and not str(asset.get("name") or "").lower().startswith("mypvpclient")
        for asset in clients
    )
    selected = []
    for asset in clients:
        name = str(asset.get("name") or "")
        if has_dedicated_full and name.lower().startswith("mypvpclient"):
            continue
        if remote_newer or name not in cached_names:
            selected.append(asset)
    return selected


def missing_editions(names: set[str]) -> list[str]:
    lowered = {name.lower() for name in names}
    has_full_fallback = any(name.startswith("mypvpclient") and name.endswith(".jar") for name in lowered)
    missing = []
    for edition, filename in EDITION_JARS.items():
        if filename in lowered:
            continue
        if edition == "Full" and has_full_fallback:
            continue
        missing.append(edition)
    return missing


def hex_rgb(value: str) -> tuple[int, int, int]:
    raw = value.lstrip("#")
    return int(raw[0:2], 16), int(raw[2:4], 16), int(raw[4:6], 16)


def shade(value: str, factor: float) -> str:
    channels = [max(0, min(255, int(channel * factor))) for channel in hex_rgb(value)]
    return f"#{channels[0]:02X}{channels[1]:02X}{channels[2]:02X}"


def mix(base: str, tint: str, amount: float) -> str:
    left = hex_rgb(base)
    right = hex_rgb(tint)
    channels = [int(left[index] + (right[index] - left[index]) * amount) for index in range(3)]
    return f"#{channels[0]:02X}{channels[1]:02X}{channels[2]:02X}"


def ease_out_cubic(t: float) -> float:
    clamped = 0.0 if t < 0 else 1.0 if t > 1 else t
    return 1 - (1 - clamped) ** 3


def paint_glow(canvas: tk.Canvas, width: int, height: int, accent: str, phase: float, background: str, state: dict) -> None:
    """Drift two soft lights. Ovals are created once, then only moved, so clicks stay responsive."""
    if width < 8 or height < 8:
        return
    rings = 4
    spots = (
        (0.24 + 0.05 * math.sin(phase * 0.35), 0.46, max(width, height) * 0.62),
        (0.72 + 0.04 * math.cos(phase * 0.28), 0.30, max(width, height) * 0.46),
    )
    key = (width, height, accent, background)
    ids = state.get("ids")
    if state.get("key") != key or not ids or len(ids) != len(spots) * rings:
        canvas.delete("glow")
        ids = []
        for _cx, _cy, _radius in spots:
            for ring in range(rings, 0, -1):
                scale = ring / rings
                amount = 0.045 + 0.14 * (1 - scale) ** 2
                ids.append(canvas.create_oval(0, 0, 0, 0, fill=mix(background, accent, amount), outline="", tags="glow"))
        state["key"] = key
        state["ids"] = ids
    index = 0
    for cx, cy, radius in spots:
        x = cx * width
        y = cy * height
        for ring in range(rings, 0, -1):
            scale = ring / rings
            reach = radius * (0.42 + 0.58 * scale)
            canvas.coords(ids[index], x - reach, y - reach, x + reach, y + reach)
            index += 1


def contrast_text(value: str) -> str:
    red, green, blue = hex_rgb(value)
    luminance = (0.299 * red + 0.587 * green + 0.114 * blue) / 255
    return "#101218" if luminance > 0.64 else "#F4F7FB"


def valid_hex(value: str) -> str | None:
    raw = value.strip()
    if not raw.startswith("#"):
        raw = "#" + raw
    if re.fullmatch(r"#[0-9A-Fa-f]{6}", raw):
        return raw.upper()
    return None


def split_address(address: str) -> tuple[str, str | None]:
    if address.startswith("["):
        end = address.find("]")
        if end == -1:
            return "", None
        host = address[1:end]
        rest = address[end + 1 :]
        if not rest:
            return host, None
        if rest.startswith(":") and rest[1:].isdigit():
            return host, rest[1:]
        return "", None
    if address.count(":") == 1:
        host, port = address.split(":")
        if port.isdigit():
            return host, port
        return "", None
    if ":" in address:
        return "", None
    return address, None


class LauncherApp(ctk.CTk):
    def __init__(self):
        super().__init__()
        ctk.set_appearance_mode("dark")
        ctk.set_default_color_theme("dark-blue")
        self.title("ZeroShift Launcher")
        self.geometry("1200x780")
        self.minsize(1020, 660)
        self.configure(fg_color=BG)
        self.events = queue.Queue()
        self.ui_calls = queue.Queue()
        self.busy = False
        self._spinning = False
        self.mod_vars = {}
        self.accent_switches = []
        self.swatches = []
        self.wrapping = []
        self.nav_buttons = {}
        self.pages = {}
        self.page = ""
        self._rise_from = 0.0
        self._rise_started = time.perf_counter()
        self._pill_y = 0.0
        self._pill_from = 0.0
        self._pill_started = time.perf_counter()
        self._progress_shown = 0.0
        self._progress_target = 0.0
        self._pill_target = 0.0
        self._pill_anim = False
        self._motion_job = None
        self._hero_w = 0
        self._hero_h = 0
        self._glow_state = {}
        self._rail_h = 22
        self._motion_alive = True
        self._wrap = 0
        self._server_sig = None
        self._server_cols = 0
        self._server_job = None
        self._rendering_servers = False
        self.fabric_lock = threading.RLock()
        self.mc_dir = minecraft_directory()
        self.mods_dir = self.mc_dir / "mods"
        self.disabled_dir = self.mods_dir / "disabled_mods"
        self.config = self.load_config()
        stored_game = str(self.config.get("mc_version") or DEFAULT_MC_VERSION)
        self.game_version = stored_game if stored_game in GAME_VERSIONS else DEFAULT_MC_VERSION
        stored_edition = str(self.config.get("edition") or "Full")
        self.edition = stored_edition if stored_edition in EDITIONS else "Full"
        self.accent = valid_hex(str(self.config.get("accent") or "")) or DEFAULT_ACCENT
        self.servers = self.stored_servers()
        stored_server = str(self.config.get("selected_server") or "")
        self.selected_server = stored_server if any(item["address"] == stored_server for item in self.servers) else ""
        self.account_name_value = str(self.config.get("account_name") or DEFAULT_ACCOUNT_NAME).strip() or DEFAULT_ACCOUNT_NAME
        stored_uuid = str(self.config.get("account_uuid") or "").replace("-", "")
        self.account_uuid_value = format_uuid(stored_uuid) if len(stored_uuid) == 32 else offline_player_uuid(self.account_name_value)
        stored_client = str(self.config.get("client_id") or "")
        self.client_id_value = stored_client if re.fullmatch(r"[0-9a-fA-F-]{36}", stored_client) else str(uuid.uuid4())
        raw_microsoft = self.config.get("microsoft")
        self.microsoft = raw_microsoft if isinstance(raw_microsoft, dict) and raw_microsoft.get("access_token") and raw_microsoft.get("name") else None
        self.login_cancel: threading.Event | None = None
        self.login_waiting = False
        self.login_url = "https://www.microsoft.com/link"

        self.grid_columnconfigure(0, minsize=248, weight=0)
        self.grid_columnconfigure(1, weight=1)
        self.grid_rowconfigure(0, weight=1)

        self.sidebar = ctk.CTkFrame(self, fg_color=SIDEBAR, corner_radius=0)
        self.sidebar.grid(row=0, column=0, rowspan=2, sticky="nsew")
        self.content = ctk.CTkFrame(self, fg_color=BG, corner_radius=0)
        self.content.grid(row=0, column=1, sticky="nsew", padx=(16, 18), pady=(16, 8))
        self.content.grid_columnconfigure(0, weight=1)
        self.content.grid_rowconfigure(0, weight=1)
        self.content.bind("<Configure>", self.on_content_resize)
        self.stage = ctk.CTkFrame(self.content, fg_color=BG, corner_radius=0)
        self.stage.place(x=0, y=0, relwidth=1, relheight=1)

        self.build_sidebar()
        self.build_play()
        self.build_mods()
        self.build_settings()
        self.build_accounts()
        self.build_log()

        self.refresh_mods()
        self.render_servers()
        self.refresh_account()
        self.refresh_hero_meta()
        self.refresh_readiness()
        self.show_page("play")
        self.after(120, self.render_servers)
        self.after(100, self.poll_events)
        self.after(200, self._ambient_tick)
        self.protocol("WM_DELETE_WINDOW", self.on_close)
        self.save_config()
        threading.Thread(target=self.install_builtin_fabric, daemon=True).start()

    def load_config(self) -> dict:
        if not CONFIG_PATH.is_file():
            return {"ram_gb": 4, "github_releases_url": ""}
        try:
            data = json.loads(CONFIG_PATH.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError):
            return {"ram_gb": 4, "github_releases_url": ""}
        if not isinstance(data, dict):
            return {"ram_gb": 4, "github_releases_url": ""}
        return data

    def stored_servers(self) -> list[dict]:
        raw = self.config.get("quick_servers") or []
        servers = []
        if not isinstance(raw, list):
            return servers
        for item in raw:
            if not isinstance(item, dict):
                continue
            name = str(item.get("name") or "").strip()[:32]
            address = str(item.get("address") or "").strip()[:128]
            if name and address and not any(character.isspace() for character in address):
                servers.append({"name": name, "address": address})
        return servers

    def save_config(self):
        payload = {
            "ram_gb": int(round(self.ram_slider.get())),
            "github_releases_url": self.github_entry.get().strip(),
            "accent": self.accent,
            "jvm_args": self.jvm_box.get("1.0", "end").strip(),
            "resolution": self.resolution_menu.get(),
            "resolution_width": self.width_entry.get().strip(),
            "resolution_height": self.height_entry.get().strip(),
            "quick_servers": self.servers,
            "selected_server": self.selected_server,
            "mc_version": self.game_version,
            "edition": self.edition,
            "account_name": self.account_name_value,
            "account_uuid": self.account_uuid_value,
            "client_id": self.client_id_value,
            "microsoft": self.microsoft,
        }
        CONFIG_PATH.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
        try:
            os.chmod(CONFIG_PATH, 0o600)
        except OSError:
            pass

    def eyebrow(self, parent, text: str):
        return ctk.CTkLabel(parent, text=text, text_color=MUTED, font=ctk.CTkFont(size=11, weight="bold"), anchor="w")

    def ghost_button(self, parent, text: str, command, width: int | None = None, height: int = 38):
        options = {
            "text": text,
            "height": height,
            "corner_radius": 12,
            "fg_color": RAISED,
            "hover_color": HOVER,
            "border_width": 1,
            "border_color": GLASS,
            "text_color": TEXT,
            "font": ctk.CTkFont(size=13, weight="bold"),
            "command": command,
        }
        if width is not None:
            options["width"] = width
        return ctk.CTkButton(parent, **options)

    def accent_swatches(self, parent):
        row = ctk.CTkFrame(parent, fg_color="transparent")
        for color, name in ACCENT_PRESETS:
            button = ctk.CTkButton(
                row,
                text="",
                width=32,
                height=32,
                corner_radius=16,
                fg_color=color,
                hover_color=shade(color, 0.82),
                command=lambda chosen=color: self.pick_accent(chosen),
            )
            button.pack(side="left", padx=(0, 8))
            self.swatches.append((color.upper(), button))
            button.configure(cursor="hand2")
            _ = name
        return row

    def card(self, parent):
        return ctk.CTkFrame(parent, fg_color=CARD, corner_radius=20, border_width=1, border_color=GLASS)

    def build_sidebar(self):
        brand = ctk.CTkFrame(self.sidebar, fg_color="transparent")
        brand.pack(fill="x", padx=18, pady=(22, 8))
        self.mark = ctk.CTkFrame(brand, width=44, height=44, corner_radius=14, fg_color=self.accent)
        self.mark.pack(side="left")
        self.mark.pack_propagate(False)
        self.mark_label = ctk.CTkLabel(
            self.mark,
            text="Z",
            text_color=contrast_text(self.accent),
            font=ctk.CTkFont(size=22, weight="bold"),
        )
        self.mark_label.place(relx=0.5, rely=0.5, anchor="center")
        titles = ctk.CTkFrame(brand, fg_color="transparent")
        titles.pack(side="left", padx=(12, 0), fill="x", expand=True)
        ctk.CTkLabel(titles, text="ZeroShift", text_color=TEXT, font=ctk.CTkFont(size=18, weight="bold"), anchor="w").pack(anchor="w")
        self.sidebar_game = ctk.CTkLabel(
            titles,
            text=f"Minecraft {self.game_version}",
            text_color=MUTED,
            font=ctk.CTkFont(size=12),
            anchor="w",
        )
        self.sidebar_game.pack(anchor="w", pady=(1, 0))

        rule = ctk.CTkFrame(self.sidebar, fg_color=GLASS, height=1, corner_radius=0)
        rule.pack(fill="x", padx=18, pady=(14, 14))

        nav = ctk.CTkFrame(self.sidebar, fg_color="transparent")
        nav.pack(fill="x", padx=12)
        self.nav = nav
        self.nav_rail = ctk.CTkFrame(self.sidebar, width=3, height=22, corner_radius=2, fg_color=self.accent)
        self.nav_rail.place(x=8, y=0)
        for key, icon, label in NAV_ITEMS:
            button = ctk.CTkButton(
                nav,
                text=f"   {icon}     {label}",
                anchor="w",
                height=44,
                corner_radius=12,
                fg_color="transparent",
                hover_color=HOVER,
                text_color=MUTED,
                font=ctk.CTkFont(size=14, weight="bold"),
                command=lambda name=key: self.show_page(name),
            )
            button.pack(fill="x", pady=2)
            self.nav_buttons[key] = button

        footer = ctk.CTkFrame(self.sidebar, fg_color="transparent")
        footer.pack(side="bottom", fill="x", padx=14, pady=16)
        self.account_chip = ctk.CTkFrame(
            footer,
            fg_color=RAISED,
            corner_radius=14,
            border_width=1,
            border_color=GLASS,
        )
        self.account_chip.pack(fill="x")
        self.account_chip_name = ctk.CTkLabel(
            self.account_chip,
            text="Account",
            text_color=TEXT,
            font=ctk.CTkFont(size=13, weight="bold"),
            anchor="w",
        )
        self.account_chip_name.pack(anchor="w", padx=12, pady=(10, 0))
        self.account_chip_kind = ctk.CTkLabel(
            self.account_chip,
            text="Not signed in",
            text_color=MUTED,
            font=ctk.CTkFont(size=12),
            anchor="w",
        )
        self.account_chip_kind.pack(anchor="w", padx=12, pady=(0, 10))

        def open_accounts(_event=None):
            self.show_page("accounts")

        def chip_enter(_event=None):
            self.account_chip.configure(fg_color=HOVER)

        def chip_leave(_event=None):
            pointer_x, pointer_y = self.account_chip.winfo_pointerxy()
            inside = self.account_chip.winfo_containing(pointer_x, pointer_y)
            if inside is not None and str(inside).startswith(str(self.account_chip)):
                return
            self.account_chip.configure(fg_color=RAISED)

        for widget in (self.account_chip, self.account_chip_name, self.account_chip_kind):
            widget.bind("<Button-1>", open_accounts)
            widget.bind("<Enter>", chip_enter)
            widget.bind("<Leave>", chip_leave)
            widget.configure(cursor="hand2")
        self.loader_label = ctk.CTkLabel(
            footer,
            text=version_label(self.game_version),
            text_color=MUTED,
            font=ctk.CTkFont(size=11),
            anchor="w",
        )
        self.loader_label.pack(anchor="w", padx=6, pady=(10, 0))

    def build_play(self):
        page = ctk.CTkFrame(self.stage, fg_color=BG, corner_radius=0)
        page.grid_columnconfigure(0, weight=3)
        page.grid_columnconfigure(1, weight=2)
        page.grid_rowconfigure(0, weight=1)
        self.pages["play"] = page

        hero = self.card(page)
        hero.grid(row=0, column=0, sticky="nsew", padx=(0, 8))
        hero.grid_columnconfigure(0, weight=1)
        hero.grid_rowconfigure(3, weight=1)

        head = ctk.CTkFrame(hero, fg_color="transparent")
        head.grid(row=0, column=0, sticky="ew", padx=22, pady=(20, 0))
        head.grid_columnconfigure(0, weight=1)
        self.hero_wash = tk.Canvas(head, height=78, highlightthickness=0, bd=0, bg=CARD)
        self.hero_wash.grid(row=0, column=0, columnspan=2, sticky="ew", pady=(0, 10))
        self.hero_wash.bind("<Configure>", self._remember_hero_size, add="+")
        self.eyebrow(head, "VERSION").grid(row=1, column=0, sticky="w")
        self.version_menu = ctk.CTkOptionMenu(
            head,
            values=[version_label(version) for version in GAME_VERSIONS],
            width=228,
            height=34,
            corner_radius=10,
            fg_color=RAISED,
            button_color=self.accent,
            button_hover_color=shade(self.accent, 0.84),
            text_color=TEXT,
            dropdown_fg_color=CARD,
            dropdown_hover_color=RAISED,
            dropdown_text_color=TEXT,
            font=ctk.CTkFont(size=13),
            dynamic_resizing=False,
            command=self.on_game_version,
        )
        self.version_menu.grid(row=1, column=1, sticky="e")
        self.version_menu.set(version_label(self.game_version))
        self.eyebrow(head, "EDITION").grid(row=2, column=0, sticky="w", pady=(8, 0))
        self.edition_menu = ctk.CTkOptionMenu(
            head,
            values=list(EDITIONS),
            width=228,
            height=34,
            corner_radius=10,
            fg_color=RAISED,
            button_color=self.accent,
            button_hover_color=shade(self.accent, 0.84),
            text_color=TEXT,
            dropdown_fg_color=CARD,
            dropdown_hover_color=RAISED,
            dropdown_text_color=TEXT,
            font=ctk.CTkFont(size=13),
            dynamic_resizing=False,
            command=self.on_edition,
        )
        self.edition_menu.grid(row=2, column=1, sticky="e", pady=(8, 0))
        self.edition_menu.set(self.edition)
        self.version_hero = ctk.CTkLabel(
            head,
            text=self.game_version,
            text_color=self.accent,
            font=ctk.CTkFont(size=52, weight="bold"),
            anchor="w",
        )
        self.version_hero.grid(row=3, column=0, columnspan=2, sticky="w", pady=(6, 0))

        meta = ctk.CTkFrame(hero, fg_color=RAISED, corner_radius=12)
        meta.grid(row=1, column=0, sticky="ew", padx=22, pady=(16, 0))
        self.hero_meta = ctk.CTkLabel(
            meta,
            text="",
            text_color=TEXT,
            font=ctk.CTkFont(size=13),
            anchor="w",
            justify="left",
            wraplength=360,
        )
        self.hero_meta.pack(anchor="w", padx=14, pady=10)
        self.readiness = ctk.CTkLabel(
            hero,
            text="",
            font=ctk.CTkFont(size=13, weight="bold"),
            anchor="w",
            justify="left",
            wraplength=360,
        )
        self.readiness.grid(row=2, column=0, sticky="ew", padx=24, pady=(10, 0))

        status_row = ctk.CTkFrame(hero, fg_color="transparent")
        status_row.grid(row=4, column=0, sticky="ew", padx=22, pady=(8, 0))
        status_row.grid_columnconfigure(1, weight=1)
        self.status_dot = ctk.CTkLabel(status_row, text="●", text_color=self.accent, width=16, font=ctk.CTkFont(size=13))
        self.status_dot.grid(row=0, column=0, sticky="w")
        self.status = ctk.CTkLabel(status_row, text="Ready.", text_color=TEXT, anchor="w", font=ctk.CTkFont(size=13))
        self.status.grid(row=0, column=1, sticky="ew", padx=6)
        self.percent_label = ctk.CTkLabel(status_row, text="", text_color=MUTED, font=ctk.CTkFont(size=12, weight="bold"), width=48)
        self.percent_label.grid(row=0, column=2, sticky="e")

        self.progress = ctk.CTkProgressBar(hero, height=8, corner_radius=6, fg_color=BG, progress_color=self.accent)
        self.progress.grid(row=5, column=0, sticky="ew", padx=22, pady=(8, 0))
        self.progress.set(0)

        self.launch_button = ctk.CTkButton(
            hero,
            text="Launch",
            height=52,
            corner_radius=14,
            fg_color=self.accent,
            hover_color=shade(self.accent, 0.84),
            text_color=contrast_text(self.accent),
            font=ctk.CTkFont(size=18, weight="bold"),
            command=self.on_launch,
        )
        self.launch_button.grid(row=6, column=0, sticky="ew", padx=22, pady=(14, 8))
        self.build_button = self.ghost_button(hero, "Build & Install Mod", self.on_build, height=36)
        self.build_button.grid(row=7, column=0, sticky="ew", padx=22, pady=(0, 20))

        quick = self.card(page)
        quick.grid(row=0, column=1, sticky="nsew", padx=(8, 0))
        quick.grid_columnconfigure(0, weight=1)
        quick.grid_rowconfigure(3, weight=1)
        self.eyebrow(quick, "QUICK JOIN").grid(row=0, column=0, sticky="w", padx=18, pady=(16, 0))
        hint = ctk.CTkLabel(
            quick,
            text="Pick a card to join that server on the next launch. Title screen leaves the launch command unchanged.",
            text_color=MUTED,
            font=ctk.CTkFont(size=12),
            anchor="w",
            justify="left",
            wraplength=240,
        )
        hint.grid(row=1, column=0, sticky="ew", padx=18, pady=(4, 0))

        form = ctk.CTkFrame(quick, fg_color="transparent")
        form.grid(row=2, column=0, sticky="ew", padx=18, pady=(12, 0))
        form.grid_columnconfigure(0, weight=1)
        self.server_name_entry = ctk.CTkEntry(
            form, placeholder_text="Server name", height=36, corner_radius=10, fg_color=BG, border_color=GLASS, text_color=TEXT
        )
        self.server_name_entry.grid(row=0, column=0, sticky="ew", pady=(0, 8))
        self.server_address_entry = ctk.CTkEntry(
            form, placeholder_text="host or host:port", height=36, corner_radius=10, fg_color=BG, border_color=GLASS, text_color=TEXT
        )
        self.server_address_entry.grid(row=1, column=0, sticky="ew", pady=(0, 8))
        self.ghost_button(form, "Add server", self.add_server, height=36).grid(row=2, column=0, sticky="ew")

        self.server_grid = ctk.CTkScrollableFrame(
            quick,
            fg_color=CARD,
            scrollbar_button_color=GLASS,
            scrollbar_button_hover_color=MUTED,
        )
        self.server_grid.grid(row=3, column=0, sticky="nsew", padx=10, pady=(12, 12))
        self.server_grid.bind("<Configure>", self.on_server_resize, add="+")

    def build_mods(self):
        page = ctk.CTkFrame(self.stage, fg_color=BG, corner_radius=0)
        page.grid_columnconfigure(0, weight=1)
        page.grid_rowconfigure(2, weight=1)
        self.pages["mods"] = page

        header = ctk.CTkFrame(page, fg_color="transparent")
        header.grid(row=0, column=0, sticky="ew", pady=(0, 2))
        header.grid_columnconfigure(0, weight=1)
        ctk.CTkLabel(header, text="Mods", text_color=TEXT, font=ctk.CTkFont(size=28, weight="bold"), anchor="w").grid(row=0, column=0, sticky="w")
        self.mod_count = ctk.CTkLabel(header, text="", text_color=MUTED, font=ctk.CTkFont(size=13))
        self.mod_count.grid(row=0, column=1, sticky="e", padx=8)
        self.ghost_button(header, "Refresh", self.refresh_mods, width=96, height=34).grid(row=0, column=2)

        hint = ctk.CTkLabel(
            page,
            text="Fabric API and the selected ZeroShift edition stay installed. Switches only move extra jars.",
            text_color=MUTED,
            font=ctk.CTkFont(size=13),
            anchor="w",
            justify="left",
        )
        hint.grid(row=1, column=0, sticky="ew", pady=(2, 10))
        self.wrapping.append(hint)

        self.mod_list = ctk.CTkScrollableFrame(
            page,
            fg_color=BG,
            scrollbar_button_color=GLASS,
            scrollbar_button_hover_color=MUTED,
        )
        self.mod_list.grid(row=2, column=0, sticky="nsew")

        updates = self.card(page)
        updates.grid(row=3, column=0, sticky="ew", pady=(12, 0))
        updates.grid_columnconfigure(0, weight=1)
        self.eyebrow(updates, "GITHUB UPDATES").grid(row=0, column=0, columnspan=2, sticky="w", padx=18, pady=(14, 0))
        ctk.CTkLabel(
            updates,
            text="Downloads every edition jar from the Releases API into the launcher cache. Launch installs only the edition selected on Play.",
            text_color=MUTED,
            font=ctk.CTkFont(size=12),
            anchor="w",
        ).grid(row=1, column=0, columnspan=2, sticky="w", padx=18, pady=(4, 0))
        self.github_entry = ctk.CTkEntry(
            updates,
            placeholder_text="https://api.github.com/repos/owner/name/releases/latest",
            height=36,
            corner_radius=10,
            fg_color=BG,
            border_color=GLASS,
            text_color=TEXT,
        )
        self.github_entry.insert(0, str(self.config.get("github_releases_url") or ""))
        self.github_entry.grid(row=2, column=0, sticky="ew", padx=(18, 8), pady=(8, 16))
        self.update_button = self.ghost_button(updates, "Check", self.on_update, width=96, height=36)
        self.update_button.grid(row=2, column=1, padx=(0, 18), pady=(8, 16))

    def build_settings(self):
        page = ctk.CTkScrollableFrame(
            self.stage,
            fg_color=BG,
            scrollbar_button_color=GLASS,
            scrollbar_button_hover_color=MUTED,
        )
        page.grid_columnconfigure(0, weight=1)
        page.grid_columnconfigure(1, weight=1)
        self.pages["settings"] = page

        ctk.CTkLabel(page, text="Settings", text_color=TEXT, font=ctk.CTkFont(size=28, weight="bold"), anchor="w").grid(
            row=0, column=0, columnspan=2, sticky="w"
        )
        settings_note = ctk.CTkLabel(
            page,
            text="Memory, window size, and the accent used on Launch.",
            text_color=MUTED,
            font=ctk.CTkFont(size=13),
            anchor="w",
        )
        settings_note.grid(row=1, column=0, columnspan=2, sticky="ew", pady=(2, 12))
        self.wrapping.append(settings_note)

        memory = self.card(page)
        memory.grid(row=2, column=0, sticky="nsew", padx=(0, 8), pady=(0, 12))
        memory.grid_columnconfigure(0, weight=1)
        self.eyebrow(memory, "MEMORY").grid(row=0, column=0, sticky="w", padx=18, pady=(16, 0))
        ram_value = min(12, max(2, int(self.config.get("ram_gb", 4))))
        ram_head = ctk.CTkFrame(memory, fg_color="transparent")
        ram_head.grid(row=1, column=0, sticky="ew", padx=18, pady=(8, 0))
        ram_head.grid_columnconfigure(0, weight=1)
        ctk.CTkLabel(ram_head, text="Allocated to the game", text_color=TEXT, font=ctk.CTkFont(size=15, weight="bold")).grid(row=0, column=0, sticky="w")
        self.ram_value_label = ctk.CTkLabel(ram_head, text=f"{ram_value} GB", text_color=self.accent, font=ctk.CTkFont(size=22, weight="bold"))
        self.ram_value_label.grid(row=0, column=1, sticky="e")
        self.ram_flag_label = ctk.CTkLabel(memory, text=f"-Xmx{ram_value}G", text_color=MUTED, font=ctk.CTkFont(family="Menlo", size=12), anchor="w")
        self.ram_flag_label.grid(row=2, column=0, sticky="w", padx=18)
        self.ram_slider = ctk.CTkSlider(
            memory,
            from_=2,
            to=12,
            number_of_steps=10,
            command=self.on_ram,
            progress_color=self.accent,
            button_color="#F4F7FB",
            button_hover_color="#FFFFFF",
            fg_color=RAISED,
        )
        self.ram_slider.set(ram_value)
        self.ram_slider.grid(row=3, column=0, sticky="ew", padx=18, pady=(10, 0))
        ticks = ctk.CTkFrame(memory, fg_color="transparent")
        ticks.grid(row=4, column=0, sticky="ew", padx=18, pady=(2, 16))
        ticks.grid_columnconfigure(1, weight=1)
        ctk.CTkLabel(ticks, text="2 GB", text_color=MUTED, font=ctk.CTkFont(size=11)).grid(row=0, column=0, sticky="w")
        ctk.CTkLabel(ticks, text="12 GB", text_color=MUTED, font=ctk.CTkFont(size=11)).grid(row=0, column=2, sticky="e")

        jvm = self.card(page)
        jvm.grid(row=3, column=0, columnspan=2, sticky="ew", pady=(0, 12))
        jvm.grid_columnconfigure(0, weight=1)
        self.eyebrow(jvm, "JVM ARGUMENTS").grid(row=0, column=0, sticky="w", padx=18, pady=(16, 0))
        jvm_hint = ctk.CTkLabel(
            jvm,
            text="These are appended after the slider's -Xmx. A second -Xmx in this box is ignored.",
            text_color=MUTED,
            font=ctk.CTkFont(size=12),
            anchor="w",
            justify="left",
        )
        jvm_hint.grid(row=1, column=0, sticky="ew", padx=18, pady=(4, 0))
        self.wrapping.append(jvm_hint)
        self.jvm_box = ctk.CTkTextbox(
            jvm,
            height=88,
            fg_color=BG,
            text_color=TEXT,
            font=ctk.CTkFont(family="Menlo", size=12),
            corner_radius=12,
            border_width=1,
            border_color=GLASS,
        )
        self.jvm_box.grid(row=2, column=0, sticky="ew", padx=18, pady=(8, 16))
        self.jvm_box.delete("1.0", "end")
        stored_jvm = str(self.config.get("jvm_args") or "")
        if stored_jvm:
            self.jvm_box.insert("1.0", stored_jvm)

        display = self.card(page)
        display.grid(row=2, column=1, sticky="nsew", padx=(8, 0), pady=(0, 12))
        display.grid_columnconfigure(0, weight=1)
        self.eyebrow(display, "RESOLUTION").grid(row=0, column=0, sticky="w", padx=18, pady=(16, 0))
        res_hint = ctk.CTkLabel(
            display,
            text="Default lets Minecraft choose the window size. Anything else sets the width and height.",
            text_color=MUTED,
            font=ctk.CTkFont(size=12),
            anchor="w",
            justify="left",
            wraplength=420,
        )
        res_hint.grid(row=1, column=0, sticky="ew", padx=18, pady=(4, 0))
        saved_resolution = str(self.config.get("resolution") or "Default")
        if saved_resolution not in RESOLUTIONS:
            saved_resolution = "Default"
        self.resolution_menu = ctk.CTkOptionMenu(
            display,
            values=list(RESOLUTIONS),
            width=220,
            height=36,
            corner_radius=10,
            fg_color=RAISED,
            button_color=self.accent,
            button_hover_color=shade(self.accent, 0.84),
            text_color=TEXT,
            dropdown_fg_color=CARD,
            dropdown_hover_color=RAISED,
            dropdown_text_color=TEXT,
            command=self.on_resolution,
            dynamic_resizing=False,
        )
        self.resolution_menu.set(saved_resolution)
        self.resolution_menu.grid(row=2, column=0, sticky="w", padx=18, pady=(8, 8))
        self.custom_res = ctk.CTkFrame(display, fg_color="transparent")
        self.custom_res.grid(row=3, column=0, sticky="ew", padx=18, pady=(0, 16))
        self.custom_res.grid_columnconfigure(0, weight=1)
        self.custom_res.grid_columnconfigure(1, weight=1)
        self.width_entry = ctk.CTkEntry(
            self.custom_res, placeholder_text="Width", height=36, corner_radius=10, fg_color=BG, border_color=GLASS, text_color=TEXT
        )
        self.height_entry = ctk.CTkEntry(
            self.custom_res, placeholder_text="Height", height=36, corner_radius=10, fg_color=BG, border_color=GLASS, text_color=TEXT
        )
        self.width_entry.grid(row=0, column=0, sticky="ew", padx=(0, 8))
        self.height_entry.grid(row=0, column=1, sticky="ew")
        self.width_entry.insert(0, str(self.config.get("resolution_width") or "1920"))
        self.height_entry.insert(0, str(self.config.get("resolution_height") or "1080"))
        self.on_resolution(saved_resolution)

        accent = self.card(page)
        accent.grid(row=4, column=0, columnspan=2, sticky="ew", pady=(0, 8))
        accent.grid_columnconfigure(0, weight=1)
        self.eyebrow(accent, "ACCENT").grid(row=0, column=0, sticky="w", padx=18, pady=(16, 0))
        accent_hint = ctk.CTkLabel(
            accent,
            text="Recolors Launch, the progress bar, and the sidebar.",
            text_color=MUTED,
            font=ctk.CTkFont(size=12),
            anchor="w",
        )
        accent_hint.grid(row=1, column=0, sticky="ew", padx=18, pady=(4, 0))
        self.accent_swatches(accent).grid(row=2, column=0, sticky="w", padx=18, pady=(10, 0))
        custom = ctk.CTkFrame(accent, fg_color="transparent")
        custom.grid(row=3, column=0, sticky="ew", padx=18, pady=(8, 16))
        custom.grid_columnconfigure(0, weight=1)
        self.accent_entry = ctk.CTkEntry(
            custom, placeholder_text="#3DDC97", height=36, corner_radius=10, fg_color=BG, border_color=GLASS, text_color=TEXT
        )
        self.accent_entry.grid(row=0, column=0, sticky="ew", padx=(0, 8))
        self.accent_entry.insert(0, self.accent)
        self.ghost_button(custom, "Apply", self.on_custom_accent, width=88, height=36).grid(row=0, column=1)

    def build_accounts(self):
        page = ctk.CTkFrame(self.stage, fg_color=BG, corner_radius=0)
        page.grid_columnconfigure(0, weight=1)
        self.pages["accounts"] = page
        ctk.CTkLabel(page, text="Accounts", text_color=TEXT, font=ctk.CTkFont(size=28, weight="bold"), anchor="w").grid(
            row=0, column=0, sticky="w"
        )
        ctk.CTkLabel(
            page,
            text="Online servers need the Microsoft session. Offline play still uses the saved name.",
            text_color=MUTED,
            font=ctk.CTkFont(size=13),
            anchor="w",
        ).grid(row=1, column=0, sticky="ew", pady=(2, 12))
        card = self.card(page)
        card.grid(row=2, column=0, sticky="ew")
        card.grid_columnconfigure(1, weight=1)
        self.account_mark = ctk.CTkFrame(card, width=72, height=72, corner_radius=22, fg_color=self.accent)
        self.account_mark.grid(row=0, column=0, rowspan=3, padx=(20, 16), pady=(20, 8), sticky="n")
        self.account_mark.grid_propagate(False)
        self.account_letter = ctk.CTkLabel(
            self.account_mark,
            text="?",
            text_color=contrast_text(self.accent),
            font=ctk.CTkFont(size=28, weight="bold"),
        )
        self.account_letter.place(relx=0.5, rely=0.5, anchor="center")
        self.account_name = ctk.CTkLabel(card, text="No account", text_color=TEXT, font=ctk.CTkFont(size=24, weight="bold"), anchor="w")
        self.account_name.grid(row=0, column=1, sticky="sw", pady=(22, 0), padx=(0, 18))
        self.account_uuid = ctk.CTkLabel(card, text="", text_color=MUTED, font=ctk.CTkFont(family="Menlo", size=12), anchor="w")
        self.account_uuid.grid(row=1, column=1, sticky="w", padx=(0, 18))
        self.account_status = ctk.CTkLabel(card, text="", text_color=MUTED, font=ctk.CTkFont(size=13), anchor="w", justify="left")
        self.account_status.grid(row=2, column=1, sticky="nw", padx=(0, 18), pady=(4, 0))
        self.wrapping.append(self.account_status)

        actions = ctk.CTkFrame(card, fg_color="transparent")
        actions.grid(row=3, column=0, columnspan=2, sticky="w", padx=20, pady=(16, 20))
        self.sign_in_button = self.ghost_button(actions, "Sign in with Microsoft", self.on_account_action, width=210)
        self.sign_in_button.pack(side="left", padx=(0, 8))
        self.ghost_button(actions, "Refresh", self.on_refresh_account, width=110).pack(side="left", padx=(0, 8))
        self.ghost_button(actions, "Open official launcher", self.on_open_official, width=190).pack(side="left")
        note = ctk.CTkLabel(
            page,
            text="You approve a code on Microsoft's site. This window does not ask for a password.",
            text_color=MUTED,
            font=ctk.CTkFont(size=13),
            anchor="w",
            justify="left",
            wraplength=680,
        )
        note.grid(row=3, column=0, sticky="ew", pady=(14, 0))
        self.wrapping.append(note)

        self.login_card = self.card(page)
        self.login_card.grid(row=4, column=0, sticky="ew", pady=(14, 0))
        self.login_card.grid_columnconfigure(0, weight=1)
        self.eyebrow(self.login_card, "MICROSOFT").grid(row=0, column=0, sticky="w", padx=22, pady=(16, 0))
        self.login_help = ctk.CTkLabel(
            self.login_card,
            text="Open the Microsoft page and enter this code.",
            text_color=MUTED,
            font=ctk.CTkFont(size=13),
            anchor="w",
            justify="left",
            wraplength=680,
        )
        self.login_help.grid(row=1, column=0, sticky="ew", padx=22, pady=(6, 0))
        self.wrapping.append(self.login_help)
        code_well = ctk.CTkFrame(self.login_card, fg_color=RAISED, corner_radius=14)
        code_well.grid(row=2, column=0, sticky="ew", padx=22, pady=(12, 0))
        self.login_code = ctk.CTkLabel(
            code_well,
            text="",
            text_color=TEXT,
            font=ctk.CTkFont(family="Menlo", size=32, weight="bold"),
            anchor="w",
        )
        self.login_code.pack(anchor="w", padx=16, pady=12)
        self.login_status = ctk.CTkLabel(
            self.login_card,
            text="Waiting for Microsoft.",
            text_color=MUTED,
            font=ctk.CTkFont(size=13),
            anchor="w",
        )
        self.login_status.grid(row=3, column=0, sticky="w", padx=22, pady=(8, 0))
        login_actions = ctk.CTkFrame(self.login_card, fg_color="transparent")
        login_actions.grid(row=4, column=0, sticky="w", padx=22, pady=(12, 18))
        self.ghost_button(login_actions, "Open page", self.on_open_login_page, width=120).pack(side="left", padx=(0, 8))
        self.ghost_button(login_actions, "Cancel", self.cancel_microsoft_login, width=110).pack(side="left")
        self.login_card.grid_remove()

    def build_log(self):
        self.log_open = False
        log_card = ctk.CTkFrame(self, fg_color=CARD, corner_radius=16, border_width=1, border_color=GLASS)
        log_card.grid(row=1, column=1, sticky="ew", padx=(16, 18), pady=(0, 14))
        log_card.grid_columnconfigure(1, weight=1)
        self.eyebrow(log_card, "ACTIVITY").grid(row=0, column=0, sticky="w", padx=(16, 10), pady=10)
        self.log_preview = ctk.CTkLabel(
            log_card,
            text="Ready.",
            text_color=MUTED,
            font=ctk.CTkFont(size=12),
            anchor="w",
        )
        self.log_preview.grid(row=0, column=1, sticky="ew", pady=10)
        self.log_toggle = self.ghost_button(log_card, "Show", self.toggle_log, width=72, height=28)
        self.log_toggle.grid(row=0, column=2, padx=(8, 12), pady=8)
        self.log = ctk.CTkTextbox(
            log_card,
            height=108,
            fg_color=BG,
            text_color="#C9D0DC",
            font=ctk.CTkFont(family="Menlo", size=12),
            corner_radius=12,
            border_width=0,
        )
        self.log.grid(row=1, column=0, columnspan=3, sticky="ew", padx=12, pady=(0, 12))
        self.log.grid_remove()
        self.log.configure(state="disabled")

    def toggle_log(self):
        self.set_log_open(not self.log_open)

    def set_log_open(self, opened: bool):
        self.log_open = opened
        if opened:
            self.log.configure(height=108)
            self.log.grid()
            self.log_toggle.configure(text="Hide")
        else:
            self.log.grid_remove()
            self.log_toggle.configure(text="Show")

    def show_page(self, name: str):
        if name not in self.pages:
            return
        previous = self.page
        changed = name != previous
        self.page = name
        incoming = self.pages[name]
        for key, frame in self.pages.items():
            if key != name:
                frame.place_forget()
        self._rise_from = 12.0 if changed and previous else 0.0
        self._rise_started = time.perf_counter()
        incoming.place(x=0, y=int(self._rise_from), relwidth=1, relheight=1)
        if previous == "":
            self.update_idletasks()
            target = self._rail_y(name)
            if target is not None:
                self._pill_y = target
                self._pill_target = target
                self.nav_rail.place(x=8, y=int(round(target)))
            self._pill_anim = False
            self.apply_accent()
        else:
            target = self._rail_y(name)
            if target is not None and abs(target - self._pill_y) > 1:
                self._pill_from = self._pill_y
                self._pill_target = target
                self._pill_started = time.perf_counter()
                self._pill_anim = True
            self._style_nav()
            if self._rise_from or self._pill_anim:
                self._kick_motion()
        if name == "accounts":
            self.refresh_account()
        if name == "play":
            self.refresh_hero_meta()
            self.refresh_readiness()

    def _remember_hero_size(self, event):
        self._hero_w = event.width
        self._hero_h = event.height

    def _rail_y(self, name: str) -> float | None:
        button = self.nav_buttons.get(name)
        if button is None:
            return None
        height = button.winfo_height()
        if height <= 10:
            return None
        rail_h = max(18, height - 16)
        if rail_h != self._rail_h:
            self._rail_h = rail_h
            self.nav_rail.configure(height=rail_h)
        return float(self.nav.winfo_y() + button.winfo_y() + (height - rail_h) / 2)

    def _style_nav(self):
        active_bg = mix(SIDEBAR, self.accent, 0.28)
        hover = mix(SIDEBAR, self.accent, 0.42)
        for key, button in self.nav_buttons.items():
            if key == self.page:
                button.configure(fg_color=active_bg, hover_color=hover, text_color=self.accent)
            else:
                button.configure(fg_color="transparent", hover_color=HOVER, text_color=MUTED)

    def _kick_motion(self):
        if self._motion_job is None and self._motion_alive:
            self._motion_job = self.after(16, self._motion_tick)

    def _motion_tick(self):
        self._motion_job = None
        if not self._motion_alive:
            return
        now = time.perf_counter()
        moving = False
        page = self.pages.get(self.page)
        if page is not None and self._rise_from:
            span = min(1.0, (now - self._rise_started) / 0.18)
            y = self._rise_from * (1 - ease_out_cubic(span))
            if span >= 1:
                self._rise_from = 0.0
                page.place(x=0, y=0, relwidth=1, relheight=1)
            else:
                page.place(x=0, y=int(round(y)), relwidth=1, relheight=1)
                moving = True
        if self._pill_anim:
            span = min(1.0, (now - self._pill_started) / 0.18)
            self._pill_y = self._pill_from + (self._pill_target - self._pill_from) * ease_out_cubic(span)
            if span >= 1:
                self._pill_y = self._pill_target
                self._pill_anim = False
            else:
                moving = True
            self.nav_rail.place(x=8, y=int(round(self._pill_y)))
        if moving:
            self._motion_job = self.after(32, self._motion_tick)

    def _ambient_tick(self):
        if not self._motion_alive:
            return
        if self.page == "play" and self._hero_w > 8 and self._hero_h > 8:
            paint_glow(self.hero_wash, self._hero_w, self._hero_h, self.accent, time.perf_counter(), CARD, self._glow_state)
        self.after(90, self._ambient_tick)

    def apply_accent(self):
        accent = self.accent
        hover = shade(accent, 0.84)
        ink = contrast_text(accent)
        self.launch_button.configure(fg_color=accent, hover_color=hover, text_color=ink)
        self.mark.configure(fg_color=accent)
        self.mark_label.configure(text_color=ink)
        if hasattr(self, "account_chip"):
            self.account_chip.configure(border_color=mix(GLASS, accent, 0.55))
        self.version_hero.configure(text_color=accent)
        self.version_menu.configure(button_color=accent, button_hover_color=hover)
        self.edition_menu.configure(button_color=accent, button_hover_color=hover)
        self.resolution_menu.configure(button_color=accent, button_hover_color=hover)
        if self.busy:
            self.progress.configure(progress_color=accent)
        else:
            self.progress.configure(progress_color=RAISED)
        self.ram_slider.configure(progress_color=accent)
        self.ram_value_label.configure(text_color=accent)
        self.account_mark.configure(fg_color=accent)
        self.account_letter.configure(text_color=ink)
        self.style_sign_in_button(accent, hover, ink)
        if not self.busy:
            self.status_dot.configure(text_color=accent)
        self.nav_rail.configure(fg_color=accent)
        self._style_nav()
        for color, button in self.swatches:
            selected = color == accent
            button.configure(border_width=2 if selected else 0, border_color="#F4F7FB")
        for switch in self.accent_switches:
            switch.configure(progress_color=accent)
        if hasattr(self, "readiness"):
            self.refresh_readiness()

    def pick_accent(self, color: str):
        parsed = valid_hex(color)
        if parsed is None:
            self.push("Accent color needs a hex value like #3DDC97.")
            return
        self.accent = parsed
        self.accent_entry.delete(0, "end")
        self.accent_entry.insert(0, parsed)
        self.apply_accent()
        self.refresh_mods()
        self._server_sig = None
        self.render_servers()
        self.save_config()

    def on_custom_accent(self):
        self.pick_accent(self.accent_entry.get())

    def on_content_resize(self, event):
        if event.widget is not self.content:
            return
        wrap = max(320, event.width - 36)
        if abs(wrap - self._wrap) < 12:
            return
        self._wrap = wrap
        for label in self.wrapping:
            label.configure(wraplength=wrap)

    def on_ram(self, value):
        gigabytes = int(round(float(value)))
        self.ram_value_label.configure(text=f"{gigabytes} GB")
        self.ram_flag_label.configure(text=f"-Xmx{gigabytes}G")
        if hasattr(self, "hero_meta"):
            self.refresh_hero_meta()

    def on_resolution(self, _value=None):
        if self.resolution_menu.get() == "Custom":
            self.custom_res.grid()
        else:
            self.custom_res.grid_remove()
        if hasattr(self, "hero_meta"):
            self.refresh_hero_meta()

    def style_sign_in_button(self, accent: str | None = None, hover: str | None = None, ink: str | None = None):
        if not hasattr(self, "sign_in_button"):
            return
        accent = accent or self.accent
        hover = hover or shade(accent, 0.84)
        ink = ink or contrast_text(accent)
        if self.login_waiting:
            self.sign_in_button.configure(text="Cancel", fg_color=RAISED, hover_color=HOVER, text_color=TEXT)
        elif self.microsoft:
            self.sign_in_button.configure(text="Sign out", fg_color=RAISED, hover_color=HOVER, text_color=TEXT)
        else:
            self.sign_in_button.configure(text="Sign in with Microsoft", fg_color=accent, hover_color=hover, text_color=ink)

    def local_account(self) -> tuple[str, str]:
        return self.account_name_value, self.account_uuid_value

    def active_identity(self) -> LaunchIdentity:
        if isinstance(self.microsoft, dict) and self.microsoft.get("name") and self.microsoft.get("uuid") and self.microsoft.get("access_token"):
            return LaunchIdentity(
                str(self.microsoft["name"]),
                format_uuid(str(self.microsoft["uuid"])),
                str(self.microsoft["access_token"]),
                str(self.microsoft.get("xuid") or "0"),
                self.client_id_value,
            )
        session = read_session(self.mc_dir)
        if session is not None:
            name, player_uuid, token = session
            return LaunchIdentity(name, player_uuid, token, microsoft_login.xuid_from_token(token), self.client_id_value)
        name, player_uuid = self.local_account()
        return LaunchIdentity(name, player_uuid, "0", "0", self.client_id_value)

    def identity_for_launch(self) -> LaunchIdentity:
        if isinstance(self.microsoft, dict) and self.microsoft.get("refresh_token") and session_stale(self.microsoft):
            profile = microsoft_login.refresh_minecraft(str(self.microsoft["refresh_token"]))
            self.ui_calls.put(lambda updated=profile: self.store_microsoft(updated))
            return LaunchIdentity(
                str(profile["name"]),
                format_uuid(str(profile["uuid"])),
                str(profile["access_token"]),
                str(profile.get("xuid") or "0"),
                self.client_id_value,
            )
        return self.active_identity()

    def on_game_version(self, label: str):
        version = next((item for item in GAME_VERSIONS if version_label(item) == label), None)
        if version is None or version == self.game_version:
            return
        self.game_version = version
        self.version_hero.configure(text=version)
        self.sidebar_game.configure(text=f"Minecraft {version}")
        self.loader_label.configure(text=version_label(version))
        self.push(f"Game version set to {version}. Launch installs the matching Fabric API.")
        if hasattr(self, "ram_slider"):
            self.save_config()

    def on_edition(self, label: str):
        if label not in EDITIONS or label == self.edition:
            return
        self.edition = label
        self.refresh_readiness()
        self.refresh_hero_meta()
        if hasattr(self, "ram_slider"):
            self.save_config()
        self.push(f"Launch will use the {label} edition.")

    def fabric_version_id(self) -> str:
        return f"fabric-loader-{LOADER_VERSION}-{self.game_version}"

    def refresh_hero_meta(self):
        who = self.active_identity()[0]
        ram = int(round(self.ram_slider.get()))
        if self.selected_server:
            server = next((item["name"] for item in self.servers if item["address"] == self.selected_server), self.selected_server)
        else:
            server = "Title screen"
        resolution = self.resolution_menu.get()
        self.hero_meta.configure(text=f"{who}    ·    {self.edition}    ·    {ram} GB    ·    {resolution}    ·    {server}")

    def refresh_readiness(self):
        edition = self.edition
        jar = self.find_edition_jar(edition)
        if jar is None:
            self.readiness.configure(
                text=f"{edition} is not downloaded yet. Open Mods and press Check.",
                text_color=AMBER,
            )
            return
        installed = self.client_jars()
        matching = [path for path in installed if edition_of_jar(path.name) == edition]
        if len(installed) == 1 and matching:
            self.readiness.configure(text=f"{edition} is the jar in the mods folder.", text_color=self.accent)
            return
        self.readiness.configure(
            text=f"{edition} is downloaded. Launch installs only that jar.",
            text_color=self.accent,
        )

    def push(self, message: str):
        self.events.put(message)

    def post_progress(self, fraction: float, label: str):
        self.ui_calls.put(lambda f=fraction, text=label: self.apply_progress(f, text))

    def apply_progress(self, fraction: float, label: str):
        if self._spinning:
            self.progress.stop()
            self._spinning = False
            self.progress.configure(mode="determinate", progress_color=self.accent)
        bounded = max(0.0, min(1.0, float(fraction)))
        self._progress_target = bounded
        self._progress_shown = bounded
        self.progress.set(bounded)
        if label:
            self.status.configure(text=label[:180])
        if bounded > 0:
            self.percent_label.configure(text=f"{int(bounded * 100)}%")

    def spin_progress(self, label: str | None = None):
        self.progress.configure(mode="indeterminate", progress_color=self.accent)
        if not self._spinning:
            self.progress.start()
            self._spinning = True
        self.percent_label.configure(text="")
        if label:
            self.status.configure(text=label[:180])

    def poll_events(self):
        try:
            while True:
                message = self.events.get_nowait()
                self.status.configure(text=message.splitlines()[-1][:180])
                if not self.busy:
                    self.status_dot.configure(text_color=self.accent)
                self.write_log(message)
        except queue.Empty:
            pass
        try:
            while True:
                action = self.ui_calls.get_nowait()
                action()
        except queue.Empty:
            pass
        self.after(100, self.poll_events)

    def write_log(self, message: str):
        text = message.rstrip()
        self.log.configure(state="normal")
        self.log.insert("end", text + "\n")
        self.log.see("end")
        self.log.configure(state="disabled")
        last = text.splitlines()[-1] if text else ""
        if hasattr(self, "log_preview"):
            self.log_preview.configure(text=last[:160] or "Ready.")

    def set_busy(self, busy: bool):
        self.busy = busy
        state = "disabled" if busy else "normal"
        self.build_button.configure(state=state)
        self.update_button.configure(state=state)
        self.launch_button.configure(state=state)
        if busy:
            self.launch_button.configure(text="Working…")
            self.status_dot.configure(text_color=AMBER)
            self.set_log_open(True)
            self.spin_progress()
        else:
            self.launch_button.configure(text="Launch")
            self.status_dot.configure(text_color=self.accent)
            if self._spinning:
                self.progress.stop()
                self._spinning = False
            self.progress.configure(mode="determinate", progress_color=RAISED)
            self._progress_target = 0.0
            self._progress_shown = 0.0
            self.progress.set(0)
            self.percent_label.configure(text="")

    def on_build(self):
        if self.busy:
            return
        self.set_busy(True)
        edition = self.edition
        self.push("Building the mod. This runs only because Build was clicked.")
        threading.Thread(target=self.build_worker, args=(edition,), daemon=True).start()

    def build_worker(self, edition: str):
        try:
            self.mods_dir.mkdir(parents=True, exist_ok=True)
            invocation = gradle_invocation()
            if invocation is None:
                self.push(
                    "The Gradle wrapper is missing. gradle/wrapper/gradle-wrapper.properties is there, "
                    "but gradlew and gradlew.bat are not. From the project folder run `gradle wrapper`, then click Build again."
                )
                return
            command, use_shell = invocation
            env = os.environ.copy()
            home = java_home()
            if home is not None:
                env["JAVA_HOME"] = str(home)
                env["PATH"] = str(home / "bin") + os.pathsep + env.get("PATH", "")
            completed = subprocess.run(
                command,
                cwd=PROJECT,
                env=env,
                text=True,
                capture_output=True,
                shell=use_shell,
            )
            tail = (completed.stdout + "\n" + completed.stderr).strip().splitlines()
            if tail:
                self.push("\n".join(tail[-12:]))
            if completed.returncode != 0:
                self.push(f"Gradle build failed (exit {completed.returncode}).")
                return
            self.push(self.install_built_jar(edition))
            self.ui_calls.put(self.refresh_mods)
            self.ui_calls.put(self.refresh_readiness)
        except Exception as error:
            self.push(f"Build failed: {error}")
        finally:
            self.ui_calls.put(lambda: self.set_busy(False))

    def install_built_jar(self, edition: str) -> str:
        harvested = self.harvest_built_jars()
        if not harvested:
            raise FileNotFoundError(f"No mod jar in {LIBS}")
        newest = max((LIBS / name for name in harvested), key=lambda path: path.stat().st_mtime)
        built_edition = edition_of_jar(newest.name) or "Full"
        if built_edition != edition:
            cached = ", ".join(sorted(harvested))
            return (
                f"Cached {cached}. This build produced {built_edition}. "
                f"The mods folder was left alone so Launch can still install {edition}."
            )
        installed = self.install_selected_edition(edition)
        return f"Installed {installed.name} ({edition}) into mods."

    def harvest_built_jars(self) -> list[str]:
        if not LIBS.is_dir():
            return []
        EDITION_CACHE.mkdir(parents=True, exist_ok=True)
        names = []
        for path in LIBS.glob("*.jar"):
            if edition_of_jar(path.name) is None:
                continue
            shutil.copy2(path, EDITION_CACHE / path.name)
            names.append(path.name)
        return names

    def cached_names(self) -> set[str]:
        if not EDITION_CACHE.is_dir():
            return set()
        return {path.name for path in EDITION_CACHE.glob("*.jar") if is_mod_jar(path) and is_client_jar(path.name)}

    def newest_jar(self, folder: Path, predicate) -> Path | None:
        if not folder.is_dir():
            return None
        matches = [path for path in folder.glob("*.jar") if is_mod_jar(path) and predicate(path.name)]
        if not matches:
            return None
        return max(matches, key=lambda path: path.stat().st_mtime)

    def find_edition_jar(self, edition: str) -> Path | None:
        """Prefer the stamped edition jar. A newer plain mypvpclient jar still counts as Full."""
        dedicated_name = EDITION_JARS[edition]
        dedicated = self.newest_jar(EDITION_CACHE, lambda name: name.lower() == dedicated_name)
        if dedicated is None:
            dedicated = self.newest_jar(self.mods_dir, lambda name: name.lower() == dedicated_name)
        if dedicated is None:
            dedicated = self.newest_jar(self.disabled_dir, lambda name: name.lower() == dedicated_name)
        if edition != "Full":
            return dedicated
        fallback = self.newest_jar(EDITION_CACHE, lambda name: name.lower().startswith("mypvpclient"))
        if fallback is None:
            fallback = self.newest_jar(self.mods_dir, lambda name: name.lower().startswith("mypvpclient"))
        if fallback is None:
            fallback = self.newest_jar(self.disabled_dir, lambda name: name.lower().startswith("mypvpclient"))
        if dedicated is None:
            return fallback
        if fallback is not None and fallback.stat().st_mtime > dedicated.stat().st_mtime + 1:
            return fallback
        return dedicated

    def install_selected_edition(self, edition: str) -> Path:
        source = self.find_edition_jar(edition)
        if source is None:
            raise FileNotFoundError(edition)
        self.mods_dir.mkdir(parents=True, exist_ok=True)
        self.disabled_dir.mkdir(parents=True, exist_ok=True)
        destination = self.mods_dir / source.name
        if source.resolve() != destination.resolve():
            partial = destination.with_suffix(".jar.part")
            shutil.copy2(source, partial)
            partial.replace(destination)
        for folder in (self.mods_dir, self.disabled_dir):
            for path in list(folder.glob("*.jar")):
                if not is_client_jar(path.name):
                    continue
                if path.resolve() == destination.resolve():
                    continue
                path.unlink()
        EDITION_CACHE.mkdir(parents=True, exist_ok=True)
        cached = EDITION_CACHE / destination.name
        if destination.resolve() != cached.resolve() and (
            not cached.is_file() or cached.stat().st_mtime < destination.stat().st_mtime
        ):
            shutil.copy2(destination, cached)
        return destination

    def fabric_api_jars(self) -> list[Path]:
        return [path for path in self.mods_dir.glob("*.jar") if is_mod_jar(path) and "fabric-api" in path.name.lower()]

    def client_jars(self) -> list[Path]:
        if not self.mods_dir.is_dir():
            return []
        return [path for path in self.mods_dir.glob("*.jar") if is_mod_jar(path) and is_client_jar(path.name)]

    def restore_builtins(self):
        with self.fabric_lock:
            self._restore_builtins()

    def _restore_builtins(self):
        """Bring Fabric API back, and the selected edition only when mods has no ZeroShift jar.

        Other edition jars stay in disabled_mods so a refresh cannot load two editions at once.
        Launch deletes those leftovers and copies the selected jar.
        """
        self.mods_dir.mkdir(parents=True, exist_ok=True)
        self.disabled_dir.mkdir(parents=True, exist_ok=True)
        have_client = any(is_client_jar(path.name) for path in self.mods_dir.glob("*.jar") if is_mod_jar(path))
        for path in list(self.disabled_dir.glob("*.jar")):
            fabric = "fabric-api" in path.name.lower()
            client = is_client_jar(path.name)
            if not fabric and not client:
                continue
            if client and (have_client or edition_of_jar(path.name) != self.edition):
                continue
            destination = self.mods_dir / path.name
            if destination.exists():
                path.unlink()
            else:
                shutil.move(str(path), str(destination))
            if client:
                have_client = True

    def install_builtin_fabric(self):
        try:
            installed = self.ensure_fabric_api()
            if installed:
                self.push(f"Fabric API {GAME_VERSIONS[self.game_version]} is built in.")
                self.ui_calls.put(self.refresh_mods)
        except Exception as error:
            self.push(f"Could not install Fabric API: {error}")
        finally:
            self.ui_calls.put(self.idle_progress)

    def idle_progress(self):
        if self.busy:
            return
        if self._spinning:
            self.progress.stop()
            self._spinning = False
        self.progress.configure(mode="determinate", progress_color=RAISED)
        self.progress.set(0)
        self.percent_label.configure(text="")

    def ensure_fabric_api(self) -> bool:
        with self.fabric_lock:
            self.restore_builtins()
            api_version = GAME_VERSIONS[self.game_version]
            expected = fabric_api_filename(api_version)
            for folder in (self.mods_dir, self.disabled_dir):
                if not folder.is_dir():
                    continue
                for path in folder.glob("*.jar"):
                    if "fabric-api" in path.name.lower() and path.name != expected:
                        path.unlink()
            destination = self.mods_dir / expected
            if destination.is_file():
                return True
            self.push(f"Downloading Fabric API {api_version}.")
            self.mods_dir.mkdir(parents=True, exist_ok=True)
            self.download_file(fabric_api_url(api_version), destination, "Fabric API", GITHUB_HEADERS)
            return True

    def download_file(self, url: str, destination: Path, label: str, headers: dict):
        partial = destination.with_suffix(".jar.part")
        with requests.get(url, headers=headers, stream=True, timeout=120) as downloaded:
            downloaded.raise_for_status()
            total = int(downloaded.headers.get("Content-Length") or 0)
            written = 0
            last_bucket = -1
            with partial.open("wb") as handle:
                for chunk in downloaded.iter_content(64 * 1024):
                    if not chunk:
                        continue
                    handle.write(chunk)
                    written += len(chunk)
                    bucket = int(written * 20 / total) if total else written // (512 * 1024)
                    if bucket != last_bucket:
                        last_bucket = bucket
                        fraction = (written / total) if total else 0
                        text = f"{label} {int(fraction * 100)}%" if total else f"{label} {written // 1024} KB"
                        self.post_progress(fraction, text)
        partial.replace(destination)
        self.post_progress(1, f"{label} ready")

    def refresh_mods(self):
        for child in self.mod_list.winfo_children():
            child.destroy()
        self.mod_vars.clear()
        self.accent_switches.clear()
        self.restore_builtins()
        fabric_jars = self.fabric_api_jars()
        client_jars = self.client_jars()
        self.mod_section("With the client")
        self.add_builtin_row(
            "Fabric API",
            fabric_jars[0].name if fabric_jars else f"Installing {GAME_VERSIONS[self.game_version]}…",
            "Built in" if fabric_jars else "Installing",
        )
        if len(client_jars) == 1:
            kind = edition_of_jar(client_jars[0].name) or "ZeroShift"
            client_detail = f"{kind} · {client_jars[0].name}"
        elif client_jars:
            client_detail = "Several ZeroShift jars. Launch keeps only the selected edition."
        else:
            client_detail = "Use Build & Install Mod, or Check"
        self.add_builtin_row(
            "ZeroShift",
            client_detail,
            "Built in" if client_jars else "Missing",
        )

        entries = []
        for path in self.mods_dir.glob("*.jar"):
            if is_mod_jar(path) and not is_builtin_mod(path.name):
                entries.append((path, True))
        for path in self.disabled_dir.glob("*.jar"):
            if is_mod_jar(path) and not is_builtin_mod(path.name):
                entries.append((path, False))
        entries.sort(key=lambda item: item[0].name.lower())
        enabled_count = sum(1 for _, enabled in entries if enabled)
        self.mod_count.configure(text=f"{enabled_count} extra on" if entries else "No extra mods")
        self.mod_section("Extra")
        if not entries:
            empty = ctk.CTkFrame(self.mod_list, fg_color=CARD, corner_radius=16, border_width=1, border_color=GLASS)
            empty.pack(fill="x", pady=5)
            ctk.CTkLabel(
                empty,
                text="No extra mods yet. Drop jars such as Sodium into the mods folder, then refresh.",
                text_color=MUTED,
                justify="left",
                anchor="w",
                font=ctk.CTkFont(size=13),
            ).pack(anchor="w", padx=16, pady=14)
        else:
            for path, enabled in entries:
                self.add_mod_row(path, enabled)

    def mod_section(self, title: str):
        ctk.CTkLabel(
            self.mod_list,
            text=title.upper(),
            text_color=MUTED,
            font=ctk.CTkFont(size=11, weight="bold"),
            anchor="w",
        ).pack(anchor="w", padx=4, pady=(12, 4))
        if hasattr(self, "readiness"):
            self.refresh_readiness()

    def add_builtin_row(self, title: str, detail: str, badge: str):
        row = ctk.CTkFrame(self.mod_list, fg_color=CARD, corner_radius=16, border_width=1, border_color=GLASS)
        row.pack(fill="x", pady=4)
        row.grid_columnconfigure(1, weight=1)
        if badge == "Built in":
            badge_color = self.accent
            badge_text = contrast_text(self.accent)
        else:
            badge_color = AMBER
            badge_text = AMBER_INK
        rail = ctk.CTkFrame(row, width=4, height=36, corner_radius=2, fg_color=badge_color)
        rail.grid(row=0, column=0, rowspan=2, padx=(14, 0), pady=12, sticky="ns")
        rail.grid_propagate(False)
        ctk.CTkLabel(row, text=title, text_color=TEXT, font=ctk.CTkFont(size=15, weight="bold"), anchor="w").grid(
            row=0, column=1, sticky="sw", padx=(12, 8), pady=(12, 0)
        )
        ctk.CTkLabel(row, text=detail, text_color=MUTED, font=ctk.CTkFont(size=12), anchor="w").grid(
            row=1, column=1, sticky="nw", padx=(12, 8), pady=(0, 12)
        )
        ctk.CTkLabel(
            row,
            text=badge,
            text_color=badge_text,
            fg_color=badge_color,
            corner_radius=8,
            font=ctk.CTkFont(size=11, weight="bold"),
            width=84,
            height=26,
        ).grid(row=0, column=2, rowspan=2, padx=(0, 14))

    def add_mod_row(self, path: Path, enabled: bool):
        row = ctk.CTkFrame(self.mod_list, fg_color=CARD, corner_radius=16, border_width=1, border_color=GLASS)
        row.pack(fill="x", pady=4)
        row.grid_columnconfigure(0, weight=1)
        ctk.CTkLabel(row, text=path.name, text_color=TEXT, font=ctk.CTkFont(size=14, weight="bold"), anchor="w", justify="left").grid(
            row=0, column=0, sticky="ew", padx=16, pady=(12, 0)
        )
        ctk.CTkLabel(
            row,
            text="Loads with the game" if enabled else "Parked in disabled_mods",
            text_color=MUTED,
            font=ctk.CTkFont(size=12),
        ).grid(row=1, column=0, sticky="w", padx=16, pady=(0, 12))
        variable = ctk.BooleanVar(value=enabled)
        switch = ctk.CTkSwitch(
            row,
            text="",
            variable=variable,
            width=46,
            progress_color=self.accent,
            button_color="#F4F7FB",
            button_hover_color="#FFFFFF",
            fg_color=GLASS,
            command=lambda current=path, flag=variable: self.toggle_mod(current, flag),
        )
        switch.grid(row=0, column=1, rowspan=2, padx=14)
        self.mod_vars[path.name] = variable
        self.accent_switches.append(switch)

    def toggle_mod(self, path: Path, variable):
        enabled = bool(variable.get())
        self.mods_dir.mkdir(parents=True, exist_ok=True)
        self.disabled_dir.mkdir(parents=True, exist_ok=True)
        source = path if path.is_file() else None
        if source is None:
            other = (self.mods_dir if not enabled else self.disabled_dir) / path.name
            source = other if other.is_file() else None
        if source is None:
            self.push(f"Could not find {path.name} to move.")
            self.refresh_mods()
            return
        destination_dir = self.mods_dir if enabled else self.disabled_dir
        destination = destination_dir / source.name
        if source.resolve() == destination.resolve():
            return
        try:
            if destination.exists():
                destination.unlink()
            shutil.move(str(source), str(destination))
            where = "mods" if enabled else "disabled_mods"
            self.push(f"Moved {source.name} to {where}.")
        except OSError as error:
            self.push(f"Could not move {source.name}: {error}")
        self.after(10, self.refresh_mods)

    def on_server_resize(self, event):
        if event.widget is not self.server_grid or event.width <= 1:
            return
        if self._server_job is not None:
            return
        self._server_job = self.after(40, self.finish_server_resize)

    def finish_server_resize(self):
        self._server_job = None
        self.render_servers()

    def render_servers(self):
        if self._rendering_servers:
            return
        width = self.server_grid.winfo_width()
        cols = max(1, (width if width > 20 else 320) // 260)
        signature = (
            cols,
            self.selected_server,
            tuple((item["name"], item["address"]) for item in self.servers),
            self.accent,
        )
        if signature == self._server_sig:
            return
        self._rendering_servers = True
        self._server_sig = signature
        self._server_cols = cols
        try:
            for child in self.server_grid.winfo_children():
                child.destroy()
            for index in range(8):
                self.server_grid.grid_columnconfigure(index, weight=0)
            cards = [("", "Title screen", "Opens the menu")]
            cards.extend((item["address"], item["name"], item["address"]) for item in self.servers)
            for index, (address, title, detail) in enumerate(cards):
                self.server_card(address, title, detail).grid(
                    row=index // cols, column=index % cols, padx=6, pady=6, sticky="nsew"
                )
            for index in range(cols):
                self.server_grid.grid_columnconfigure(index, weight=1, uniform="servers")
        finally:
            self._rendering_servers = False

    def server_card(self, address: str, title: str, detail: str):
        selected = address == self.selected_server
        normal = mix(CARD, self.accent, 0.28) if selected else RAISED
        border = self.accent if selected else GLASS
        hover_bg = mix(CARD, self.accent, 0.42) if selected else HOVER
        card = ctk.CTkFrame(
            self.server_grid,
            fg_color=normal,
            corner_radius=14,
            border_width=2 if selected else 1,
            border_color=border,
        )
        card.grid_columnconfigure(0, weight=1)
        name = ctk.CTkLabel(card, text=title, text_color=TEXT, font=ctk.CTkFont(size=14, weight="bold"), anchor="w")
        name.grid(row=0, column=0, sticky="ew", padx=14, pady=(12, 0))
        subtitle = ctk.CTkLabel(
            card,
            text=detail,
            text_color=self.accent if selected else MUTED,
            font=ctk.CTkFont(size=12),
            anchor="w",
        )
        subtitle.grid(row=1, column=0, sticky="ew", padx=14, pady=(2, 12))
        if address:
            remove = ctk.CTkButton(
                card,
                text="×",
                width=28,
                height=28,
                corner_radius=8,
                fg_color="transparent",
                hover_color="#5C3336",
                text_color=MUTED,
                font=ctk.CTkFont(size=16),
                command=lambda current=address: self.remove_server(current),
            )
            remove.grid(row=0, column=1, rowspan=2, padx=(0, 8))

        def select(_event=None, current=address):
            self.select_server(current)

        def enter(_event, panel=card, color=hover_bg):
            panel.configure(fg_color=color)

        def leave(_event, panel=card, color=normal, edge=border):
            pointer_x, pointer_y = panel.winfo_pointerxy()
            inside = panel.winfo_containing(pointer_x, pointer_y)
            if inside is not None and str(inside).startswith(str(panel)):
                return
            panel.configure(fg_color=color, border_color=edge)

        for widget in (card, name, subtitle):
            widget.bind("<Button-1>", select)
            widget.bind("<Enter>", enter)
            widget.bind("<Leave>", leave)
            widget.configure(cursor="hand2")
        return card

    def select_server(self, address: str):
        self.selected_server = address
        self._server_sig = None
        self.render_servers()
        self.refresh_hero_meta()
        self.save_config()
        if address:
            self.push(f"Next launch joins {address}.")
        else:
            self.push("Next launch opens the title screen.")

    def add_server(self):
        name = self.server_name_entry.get().strip()
        address = self.server_address_entry.get().strip()
        if not name or not address:
            self.push("Add a server name and an address (host or host:port).")
            return
        if any(character.isspace() for character in address) or len(name) > 32 or len(address) > 128:
            self.push("Use a short name and an address without spaces.")
            return
        host, port = split_address(address)
        if not host or (port is not None and not 1 <= int(port) <= 65535):
            self.push("That address needs a host and an optional port from 1 to 65535.")
            return
        normalized = host if port is None else f"{host}:{port}"
        self.servers = [item for item in self.servers if item["address"] != normalized]
        self.servers.append({"name": name, "address": normalized})
        self.selected_server = normalized
        self.server_name_entry.delete(0, "end")
        self.server_address_entry.delete(0, "end")
        self._server_sig = None
        self.render_servers()
        self.refresh_hero_meta()
        self.save_config()
        self.push(f"Saved {name}. The next launch joins {normalized}.")

    def remove_server(self, address: str):
        self.servers = [item for item in self.servers if item["address"] != address]
        if self.selected_server == address:
            self.selected_server = ""
            self.refresh_hero_meta()
        self._server_sig = None
        self.render_servers()
        self.save_config()
        self.push(f"Removed {address}.")

    def on_update(self):
        if self.busy:
            return
        url = self.github_entry.get().strip()
        self.save_config()
        if not url:
            self.push("Set a GitHub Releases API URL first. Nothing was downloaded.")
            return
        self.set_busy(True)
        self.push("Checking GitHub releases.")
        threading.Thread(target=self.update_worker, args=(url,), daemon=True).start()

    def update_worker(self, url: str):
        try:
            response = requests.get(url, headers=GITHUB_HEADERS, timeout=30)
            response.raise_for_status()
            payload = response.json()
            release = payload[0] if isinstance(payload, list) and payload else payload
            if not isinstance(release, dict):
                self.push("The releases response did not contain a release object.")
                return
            tag = str(release.get("tag_name") or release.get("name") or "")
            assets = release.get("assets") or []
            remote_version = tag or local_mod_version()
            local_version = local_mod_version()
            cached = self.cached_names()
            chosen = select_edition_assets(assets, cached, remote_version, local_version)
            if not chosen and not any(edition_of_jar(str(asset.get("name") or "")) for asset in assets if isinstance(asset, dict)):
                self.push(f"Release {tag or '(untitled)'} has no ZeroShift jar.")
                return
            EDITION_CACHE.mkdir(parents=True, exist_ok=True)
            downloaded = []
            for asset in chosen:
                name = str(asset["name"])
                download = str(asset["browser_download_url"])
                destination = EDITION_CACHE / name
                self.push(f"Downloading {name} from {tag}.")
                self.download_file(download, destination, name, GITHUB_HEADERS)
                downloaded.append(name)
            present = cached | set(downloaded)
            missing = missing_editions(present)
            newer = version_key(remote_version) > version_key(local_version)
            lead = f"Release {tag} is newer than {local_version}. " if newer and downloaded else ""
            if downloaded:
                got = ", ".join(downloaded)
                if missing:
                    self.push(f"{lead}Cached {got}. This release does not include {', '.join(missing)}.")
                else:
                    self.push(f"{lead}Cached {got}. Launch installs the edition selected on Play.")
            elif missing:
                self.push(
                    f"Release {tag or '(untitled)'} does not include {', '.join(missing)}. Nothing new to download."
                )
            else:
                self.push(f"Editions are already cached. Release {tag or '(untitled)'} matches local {local_version}.")
            self.ui_calls.put(self.refresh_mods)
        except Exception as error:
            self.push(f"Update check failed: {error}")
        finally:
            self.ui_calls.put(lambda: self.set_busy(False))

    def extra_jvm_arguments(self) -> list[str]:
        raw = self.jvm_box.get("1.0", "end").strip()
        if not raw:
            return []
        try:
            parts = shlex.split(raw, posix=os.name != "nt")
        except ValueError as error:
            raise ValueError(f"JVM arguments: {error}") from error
        cleaned = []
        skip_next = False
        for part in parts:
            if skip_next:
                skip_next = False
                continue
            if part == "-Xmx":
                skip_next = True
                continue
            if part.startswith("-Xmx"):
                continue
            cleaned.append(part)
        return cleaned

    def resolution_pair(self) -> tuple[str, str] | None:
        choice = self.resolution_menu.get()
        if choice == "Default":
            return None
        if choice == "Custom":
            width = self.width_entry.get().strip()
            height = self.height_entry.get().strip()
        else:
            width, height = choice.split("×")
        if not width.isdigit() or not height.isdigit():
            raise ValueError("Resolution needs whole pixel sizes.")
        if int(width) < 320 or int(height) < 240 or int(width) > 7680 or int(height) > 4320:
            raise ValueError("Resolution must be between 320×240 and 7680×4320.")
        return width, height

    def on_launch(self):
        if self.busy:
            return
        try:
            extra = self.extra_jvm_arguments()
            resolution = self.resolution_pair()
        except ValueError as error:
            self.push(str(error))
            return
        self.save_config()
        ram = int(round(self.ram_slider.get()))
        server = self.selected_server if any(item["address"] == self.selected_server for item in self.servers) else ""
        if self.active_identity().token == "0" and server:
            self.show_page("accounts")
            self.push(f"{server} needs a Microsoft session. Sign in, then press Launch again.")
            self.start_microsoft_login()
            return
        self.set_busy(True)
        edition = self.edition
        self.push(f"Preparing Fabric {self.game_version} with the {edition} edition.")
        threading.Thread(target=self.launch_worker, args=(ram, extra, resolution, server, edition), daemon=True).start()

    def launch_worker(self, ram: int, extra_jvm: list[str], resolution: tuple[str, str] | None, server: str, edition: str):
        try:
            self.mods_dir.mkdir(parents=True, exist_ok=True)
            try:
                self.ensure_fabric_api()
            except Exception as error:
                self.push(f"Launch stopped. Fabric API could not be installed: {error}")
                return
            try:
                installed = self.install_selected_edition(edition)
            except FileNotFoundError:
                self.push(f"Launch stopped. {edition} is not downloaded. Open Mods and press Check.")
                return
            self.push(f"Using the {edition} edition ({installed.name}).")
            self.ui_calls.put(self.refresh_mods)
            if not self.client_jars():
                self.push("Launch stopped. Build & Install Mod first so ZeroShift is in mods/.")
                return
            try:
                identity = self.identity_for_launch()
            except microsoft_login.LoginError as error:
                self.ui_calls.put(lambda: self.clear_microsoft(save=True))
                self.push(str(error))
                return
            username, player_uuid, token = identity.name, identity.uuid, identity.token
            self.ui_calls.put(lambda: self.spin_progress(f"Checking the Fabric {self.game_version} profile."))
            self.ensure_fabric_profile()
            options = {
                "username": username,
                "uuid": player_uuid,
                "token": token,
                # IPv6 TLS to the local web filter never finishes, so the Mojang blocklist
                # download hangs and every multiplayer join stays on Connecting.
                "jvmArguments": [f"-Xmx{ram}G", "-Djava.net.preferIPv4Stack=true", *extra_jvm],
                "launcherName": "ZeroShift Launcher",
                "launcherVersion": local_mod_version(),
                "gameDirectory": str(self.mc_dir),
            }
            if resolution is not None:
                options["customResolution"] = True
                options["resolutionWidth"] = resolution[0]
                options["resolutionHeight"] = resolution[1]
            joined = "the title screen"
            if server:
                host, port = split_address(server)
                options["server"] = host
                joined = host
                if port:
                    options["port"] = port
                    joined = f"{host}:{port}"
            home = java_home()
            if home is not None:
                options["executablePath"] = str(java_binary(home))
            else:
                self.push("Java 25 was not found. Launch will use whatever java is on PATH. Minecraft 26.2 needs Java 25 or newer.")
            command = minecraft_launcher_lib.command.get_minecraft_command(
                self.fabric_version_id(),
                str(self.mc_dir),
                options,
            )
            command = fill_session_placeholders(command, identity.client_id, identity.xuid)
            subprocess.Popen(command, cwd=str(self.mc_dir))
            extra_note = (" " + " ".join(extra_jvm)) if extra_jvm else ""
            res_note = "default resolution" if resolution is None else f"{resolution[0]}x{resolution[1]}"
            self.push(
                f"Launched {self.fabric_version_id()} ({edition}) as {username} with -Xmx{ram}G{extra_note}, {res_note}, {joined}."
            )
        except Exception as error:
            self.push(f"Launch failed: {error}")
        finally:
            self.ui_calls.put(lambda: self.set_busy(False))

    def ensure_fabric_profile(self):
        version_id = self.fabric_version_id()
        version_json = self.mc_dir / "versions" / version_id / f"{version_id}.json"
        callback = self.fabric_callback()
        if not version_json.is_file():
            self.push(f"Installing Fabric {LOADER_VERSION} for {self.game_version}.")
            fabric_module = getattr(minecraft_launcher_lib, "fabric", None)
            if fabric_module is not None and hasattr(fabric_module, "install_fabric"):
                fabric_module.install_fabric(self.game_version, str(self.mc_dir), loader_version=LOADER_VERSION, callback=callback)
            else:
                loader = minecraft_launcher_lib.mod_loader.get_mod_loader("fabric")
                try:
                    loader.install(self.game_version, str(self.mc_dir), loader_version=LOADER_VERSION, callback=callback)
                except TypeError:
                    loader.install(self.game_version, str(self.mc_dir), callback=callback)
        self.push(f"Checking the Fabric {self.game_version} profile.")
        minecraft_launcher_lib.install.install_minecraft_version(version_id, str(self.mc_dir), callback=callback)

    def fabric_callback(self):
        maximum = {"value": 1}

        def set_status(text):
            self.push(str(text))

        def set_max(value):
            maximum["value"] = max(int(value), 1)

        def set_progress(value):
            fraction = int(value) / maximum["value"]
            self.post_progress(fraction, "")

        return {"setStatus": set_status, "setProgress": set_progress, "setMax": set_max}

    def refresh_account(self):
        identity = self.active_identity()
        self.account_name.configure(text=identity.name)
        self.account_uuid.configure(text=identity.uuid)
        self.account_letter.configure(text=identity.name[:1].upper())
        if isinstance(self.microsoft, dict) and self.microsoft.get("access_token"):
            status = "Microsoft account. Online servers accept this session."
            kind = "Microsoft"
        elif read_session(self.mc_dir) is not None:
            status = "Cached session from the official launcher."
            kind = "Cached session"
        else:
            status = "Offline profile. Online servers reject this with Invalid session."
            kind = "Offline"
        self.account_status.configure(text=status)
        if hasattr(self, "account_chip_name"):
            self.account_chip_name.configure(text=identity.name)
            self.account_chip_kind.configure(text=kind)
        self.style_sign_in_button()

    def on_account_action(self):
        if self.login_waiting:
            self.cancel_microsoft_login()
            return
        if self.microsoft:
            self.clear_microsoft()
            self.push("Signed out. Online servers will reject the offline profile.")
            return
        self.start_microsoft_login()

    def start_microsoft_login(self):
        if self.login_waiting:
            self.show_page("accounts")
            return
        self.login_waiting = True
        self.login_cancel = threading.Event()
        self.login_code.configure(text="")
        self.login_status.configure(text="Asking Microsoft for a code.")
        self.login_card.grid()
        self.style_sign_in_button()
        self.show_page("accounts")
        threading.Thread(target=self.login_worker, daemon=True).start()

    def login_worker(self):
        cancel = self.login_cancel
        if cancel is None:
            return
        try:
            device = microsoft_login.request_device_code()
            code = str(device.get("user_code") or "")
            uri = str(device.get("verification_uri") or "https://www.microsoft.com/link")
            self.ui_calls.put(lambda: self.show_login_code(code, uri))
            try:
                webbrowser.open(f"https://www.microsoft.com/link?otc={code}")
            except OSError:
                pass
            msa = microsoft_login.poll_msa_token(device, cancel)
            profile = microsoft_login.minecraft_from_msa(str(msa["access_token"]), str(msa.get("refresh_token") or ""))
        except microsoft_login.LoginError as error:
            message = str(error)
            self.ui_calls.put(lambda: self.fail_microsoft_login(message))
            return
        except requests.RequestException:
            self.ui_calls.put(lambda: self.fail_microsoft_login("Could not reach Microsoft. Check the network and try again."))
            return
        self.ui_calls.put(lambda: self.finish_microsoft_login(profile))

    def show_login_code(self, code: str, uri: str):
        if not self.login_waiting:
            return
        self.login_url = uri or "https://www.microsoft.com/link"
        self.login_code.configure(text=code)
        self.login_status.configure(text="Waiting for you to approve this code.")
        self.login_card.grid()

    def on_open_login_page(self):
        webbrowser.open(self.login_url or "https://www.microsoft.com/link")

    def finish_microsoft_login(self, profile: dict):
        self.login_waiting = False
        self.login_cancel = None
        self.login_card.grid_remove()
        self.store_microsoft(profile)
        self.push(f"Signed in as {profile['name']}. Press Launch again.")

    def fail_microsoft_login(self, message: str):
        self.login_waiting = False
        self.login_cancel = None
        self.login_card.grid_remove()
        self.style_sign_in_button()
        self.push(message)

    def cancel_microsoft_login(self):
        if self.login_cancel is not None:
            self.login_cancel.set()
        self.login_waiting = False
        self.login_cancel = None
        self.login_card.grid_remove()
        self.style_sign_in_button()

    def store_microsoft(self, profile: dict):
        self.microsoft = {
            "name": str(profile.get("name") or ""),
            "uuid": format_uuid(str(profile.get("uuid") or "")),
            "xuid": str(profile.get("xuid") or "0"),
            "access_token": str(profile.get("access_token") or ""),
            "refresh_token": str(profile.get("refresh_token") or ""),
            "expires_in": int(profile.get("expires_in") or 86400),
            "obtained_at": float(profile.get("obtained_at") or time.time()),
        }
        self.refresh_account()
        self.refresh_hero_meta()
        self.save_config()

    def clear_microsoft(self, save: bool = True):
        self.microsoft = None
        self.refresh_account()
        self.refresh_hero_meta()
        if save:
            self.save_config()

    def on_refresh_account(self):
        self.refresh_account()
        self.refresh_hero_meta()
        identity = self.active_identity()
        if identity.token != "0":
            self.push(f"Using the Microsoft session for {identity.name}.")
        else:
            self.push(f"Using offline profile {identity.name}. Online servers will reject it.")

    def on_open_official(self):
        problem = open_official_minecraft()
        if problem:
            self.push(problem)
            return
        self.push("Opened the official Minecraft launcher.")

    def on_close(self):
        self._motion_alive = False
        try:
            self.save_config()
        except OSError:
            pass
        self.destroy()


if __name__ == "__main__":
    LauncherApp().mainloop()
