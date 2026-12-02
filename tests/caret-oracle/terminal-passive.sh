#!/bin/sh
# Disposable lab only. Input is echoed by the terminal into cat, never a shell.
set -eu
kind=${1:-block}
case "$kind" in block) shape=+uc;; underline) shape=-uc;; *) exit 2;; esac
case "${2:-magenta}" in magenta) color='#ff00ff';; white) color='#ffffff';; *) exit 2;; esac
exec xterm -ah -title CaretTerminal -name CaretTerminal -geometry 90x24+0+0 \
  -fa 'DejaVu Sans Mono' -fs 14 -bg '#101010' -fg '#ffffff' -cr "$color" \
  +bc "$shape" -e cat
