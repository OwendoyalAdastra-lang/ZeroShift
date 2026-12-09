#!/bin/bash
# Build MyPvPClient.app from the launcher sources. Does not pip install, sign in, or build the Fabric mod.
set -euo pipefail

SRC="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$SRC/../.." && pwd)"
APP="$ROOT/MyPvPClient.app"
PYTHON_HOME="/Library/Frameworks/Python.framework/Versions/3.14"
PYTHON_INCLUDE="$PYTHON_HOME/include/python3.14"
PYTHON_LIBDIR="$PYTHON_HOME/lib/python3.14/config-3.14-darwin"

if [[ ! -x "$PYTHON_HOME/bin/python3" ]]; then
	echo "Python 3.14 framework not found at $PYTHON_HOME" >&2
	exit 1
fi
if [[ ! -f "$SRC/AppIcon.png" ]]; then
	echo "Missing $SRC/AppIcon.png" >&2
	exit 1
fi

rm -rf "$APP"
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources"

clang -arch arm64 -mmacosx-version-min=12.0 -O2 \
	-I"$PYTHON_INCLUDE" \
	-L"$PYTHON_LIBDIR" \
	-L"$PYTHON_HOME/lib" \
	-o "$APP/Contents/MacOS/MyPvPClient" \
	"$SRC/main.c" \
	-lpython3.14 -ldl -framework CoreFoundation

cp "$SRC/bootstrap.py" "$APP/Contents/Resources/bootstrap.py"
cp "$SRC/Info.plist" "$APP/Contents/Info.plist"
printf 'APPLMPVP' > "$APP/Contents/PkgInfo"

ICONSET="$(mktemp -d)/AppIcon.iconset"
mkdir -p "$ICONSET"
sips -z 16 16 "$SRC/AppIcon.png" --out "$ICONSET/icon_16x16.png" >/dev/null
sips -z 32 32 "$SRC/AppIcon.png" --out "$ICONSET/icon_16x16@2x.png" >/dev/null
sips -z 32 32 "$SRC/AppIcon.png" --out "$ICONSET/icon_32x32.png" >/dev/null
sips -z 64 64 "$SRC/AppIcon.png" --out "$ICONSET/icon_32x32@2x.png" >/dev/null
sips -z 128 128 "$SRC/AppIcon.png" --out "$ICONSET/icon_128x128.png" >/dev/null
sips -z 256 256 "$SRC/AppIcon.png" --out "$ICONSET/icon_128x128@2x.png" >/dev/null
sips -z 256 256 "$SRC/AppIcon.png" --out "$ICONSET/icon_256x256.png" >/dev/null
sips -z 512 512 "$SRC/AppIcon.png" --out "$ICONSET/icon_256x256@2x.png" >/dev/null
sips -z 512 512 "$SRC/AppIcon.png" --out "$ICONSET/icon_512x512.png" >/dev/null
sips -z 1024 1024 "$SRC/AppIcon.png" --out "$ICONSET/icon_512x512@2x.png" >/dev/null
iconutil -c icns "$ICONSET" -o "$APP/Contents/Resources/AppIcon.icns"
rm -rf "$(dirname "$ICONSET")"

chmod 755 "$APP/Contents/MacOS/MyPvPClient"
codesign --force --sign - --identifier com.mypvpclient.launcher "$APP"

mkdir -p "$HOME/Applications"
ln -sfn "$APP" "$HOME/Applications/MyPvPClient.app"

echo "Built $APP"
