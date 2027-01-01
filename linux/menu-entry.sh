#!/usr/bin/env bash
# Adds a menu entry for the unpacked archive / legt einen Menüeintrag für das entpackte Archiv an. No sudo, repeatable. Remove / entfernen: bash menu-entry.sh remove
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd); A=$HOME/.local/share/applications; S=$HOME/.local/share/icons/hicolor/scalable/apps
if [[ ${1:-} == remove ]]; then rm -f "$A/yashelf.desktop" "$S/yashelf.svg"; echo "Menu entry removed / Menüeintrag entfernt"; exit 0; fi
mkdir -p "$A" "$S"; install -m 644 "$HERE/yashelf.svg" "$S/"
LINE="Exec=\"$HERE/yashelf\""; while IFS= read -r l; do [[ $l == Exec=* ]] && l=$LINE; printf '%s\n' "$l"; done < "$HERE/yashelf.desktop" > "$A/yashelf.desktop"
echo "Menu entry added / Menüeintrag angelegt: YAShelf"
