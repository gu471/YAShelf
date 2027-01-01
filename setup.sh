#!/usr/bin/env bash
# setup.sh – create menu entries and icons on this computer (repeatable, no sudo).
# YASHELF_LAUNCHERS = folder with your own launchers (default: this folder), YASHELF_START and YASHELF_DEVELOP = their file names.
set -euo pipefail
P=$(cd "$(dirname "$0")" && pwd); Q=${YASHELF_LAUNCHERS:-$P}; A=$HOME/.local/share/applications; S=$HOME/.local/share/icons/hicolor/scalable/apps
mkdir -p "$A" "$S"; install -m 644 "$P"/icons/*.svg "$S/"
entry() { printf '[Desktop Entry]\nType=Application\nName=%s\nComment=%s\nComment[de]=%s\nExec=bash "%s"\nIcon=%s\nTerminal=false\nCategories=Office;\nStartupWMClass=%s\n' "$2" "$3" "$4" "$Q/$5" "$1" "$1" > "$A/$1.desktop"; }
entry yashelf "YAShelf" "Your own books: search, sort, series" "Eigene Bücher: suchen, sortieren, Reihen" "${YASHELF_START:-start}"
entry yashelf-dev "YAShelf (dev)" "Development version with test data" "Entwicklungsfassung mit Testdaten" "${YASHELF_DEVELOP:-develop}"
rm -f "$A/yashelf-entwicklung.desktop" "$S/yashelf-entwicklung.svg"   # names used up to 0.3.0
desktop-file-validate "$A/yashelf.desktop" "$A/yashelf-dev.desktop"
gtk-update-icon-cache -q -t "$HOME/.local/share/icons/hicolor" 2>/dev/null || true
echo "Menu entries \"YAShelf\" and \"YAShelf (dev)\" created."
[[ -f $HOME/.local/share/yashelf/program/BUILD ]] || echo "The program itself is still missing here: bash $P/build release"
