#!/bin/sh
cd "$(dirname "$0")" || exit 1
if command -v python3 >/dev/null 2>&1; then
  exec python3 launcher.py
fi
echo "Python 3 was not found. Install it, then from this folder run:"
echo "  python3 -m pip install -r requirements.txt"
exit 1
