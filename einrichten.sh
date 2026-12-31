#!/usr/bin/env bash
# einrichten.sh – Menüeinträge und Symbole auf diesem Rechner anlegen (wiederholbar, ohne sudo).
# YASHELF_STARTER = Ordner mit eigenen Fassungen von „starten“ und „entwickeln“ (Vorgabe: dieser Ordner).
set -euo pipefail
P=$(cd "$(dirname "$0")" && pwd); Q=${YASHELF_STARTER:-$P}; A=$HOME/.local/share/applications; S=$HOME/.local/share/icons/hicolor/scalable/apps
mkdir -p "$A" "$S"; install -m 644 "$P"/symbole/*.svg "$S/"
eintrag() { printf '[Desktop Entry]\nType=Application\nName=%s\nComment=%s\nExec=bash "%s"\nIcon=%s\nTerminal=false\nCategories=Office;\nStartupWMClass=%s\n' "$2" "$3" "$Q/$4" "$1" "$1" > "$A/$1.desktop"; }
eintrag yashelf "YAShelf" "Eigene Bücher: suchen, sortieren, Reihen" starten
eintrag yashelf-entwicklung "YAShelf (Entw.)" "Entwicklungsfassung mit Testdaten" entwickeln
desktop-file-validate "$A/yashelf.desktop" "$A/yashelf-entwicklung.desktop"
gtk-update-icon-cache -q -t "$HOME/.local/share/icons/hicolor" 2>/dev/null || true
echo "Menüeinträge „YAShelf“ und „YAShelf (Entw.)“ angelegt."
[[ -f $HOME/.local/share/yashelf/programm/FASSUNG ]] || echo "Hier fehlt noch das Programm: bash $P/bau freigeben"
