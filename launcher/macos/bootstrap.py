"""Start launcher/launcher.py from the MyPvPClient macOS app.

The app bundle does not copy the launcher or its config. This script finds the
Gradle repo and runs launcher.py so Microsoft sign-in stays in
launcher/launcher_config.json.
"""

import os
import runpy
import subprocess
import sys
from pathlib import Path

REQUIRED = ("customtkinter", "minecraft_launcher_lib", "requests")


def tell(message: str) -> None:
    subprocess.run(
        [
            "/usr/bin/osascript",
            "-e",
            "on run argv",
            "-e",
            'display dialog (item 1 of argv) with title "MyPvPClient" buttons {"OK"} default button 1 with icon caution',
            "-e",
            "end run",
            message,
        ],
        check=False,
    )
    os._exit(1)


def looks_like_repo(path: Path) -> bool:
    return (path / "launcher" / "launcher.py").is_file() and (path / "build.gradle").is_file()


def repo_root() -> Path:
    executable = Path(os.environ.get("MYPVP_EXECUTABLE") or sys.executable).resolve()
    candidates = []
    if len(executable.parents) > 3:
        candidates.append(executable.parents[3])
    home = os.environ.get("MYPVPCLIENT_HOME")
    if home:
        candidates.append(Path(home).expanduser())
    candidates.append(Path("/Users/skye/mypvpclient"))
    for candidate in candidates:
        if looks_like_repo(candidate):
            return candidate
    tell(
        "MyPvPClient could not find the project folder.\n\n"
        "The app looks next to itself for launcher/launcher.py and build.gradle, "
        "then MYPVPCLIENT_HOME, then /Users/skye/mypvpclient."
    )
    raise SystemExit(1)


def missing_packages() -> list[str]:
    missing = []
    for name in REQUIRED:
        try:
            __import__(name)
        except ModuleNotFoundError:
            missing.append(name)
    return missing


def main() -> None:
    os.environ.setdefault("TK_SILENCE_DEPRECATION", "1")
    repo = repo_root()
    missing = missing_packages()
    if missing:
        tell(
            "Missing Python packages: "
            + ", ".join(missing)
            + ".\n\nFrom the launcher folder, run:\n"
            "python3 -m pip install -r requirements.txt"
        )
    launcher_dir = repo / "launcher"
    os.chdir(launcher_dir)
    sys.path.insert(0, str(launcher_dir))
    try:
        runpy.run_path(str(launcher_dir / "launcher.py"), run_name="__main__")
    except SystemExit as exit_error:
        code = exit_error.code
        if code in (0, None):
            return
        if isinstance(code, int):
            os._exit(code)
        tell(str(code))
    except Exception as error:
        tell(f"The launcher stopped.\n\n{type(error).__name__}: {error}")


if __name__ == "__main__":
    main()
