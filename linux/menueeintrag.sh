#!/usr/bin/env bash
# Legt für das entpackte Archiv einen Menüeintrag an / adds a menu entry for the unpacked archive. Ohne sudo, wiederholbar. Entfernen / remove: bash menueeintrag.sh weg
set -euo pipefail
ORT=$(cd "$(dirname "$0")" && pwd); A=$HOME/.local/share/applications; S=$HOME/.local/share/icons/hicolor/scalable/apps
if [[ ${1:-} == weg ]]; then rm -f "$A/yashelf.desktop" "$S/yashelf.svg"; echo "Menüeintrag entfernt / menu entry removed"; exit 0; fi
mkdir -p "$A" "$S"; install -m 644 "$ORT/yashelf.svg" "$S/"
ZEILE="Exec=\"$ORT/yashelf\""; while IFS= read -r z; do [[ $z == Exec=* ]] && z=$ZEILE; printf '%s\n' "$z"; done < "$ORT/yashelf.desktop" > "$A/yashelf.desktop"
echo "Menüeintrag angelegt / menu entry added: YAShelf"
