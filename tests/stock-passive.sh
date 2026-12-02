#!/bin/sh
# Disposable lab only. All remote keyboard input goes to cat, never a shell.
set -eu
export DISPLAY=:1
dir=/tmp/guac-stock-passive
mkdir -p "$dir"
case "${1:-}" in
 start)
  if [ -f "$dir/window.pid" ]; then
   prior=$(cat "$dir/window.pid")
   if [ -r "/proc/$prior/cmdline" ] && tr '\000' ' ' < "/proc/$prior/cmdline" | grep -q 'GuacStockPassive'; then exit 1; fi
  fi
  : > "$dir/input"
  rm -f "$dir/outgoing" "$dir/returned"
  printf stock-initial | xclip -selection clipboard -i
  xterm -T GuacStockPassive -geometry 90x30+0+0 -e sh -c 'cat > /tmp/guac-stock-passive/input; sleep 300' >/dev/null 2>&1 &
  echo $! > "$dir/window.pid"
  sleep 1
  window=$(xdotool search --name '^GuacStockPassive$' | tail -n 1)
  test -n "$window"
  xdotool windowraise "$window" windowfocus "$window"
  ;;
 watch)
  i=0
  while [ "$i" -lt 900 ]; do
   value=$(xclip -selection clipboard -o 2>/dev/null || true)
   if [ "$value" = lab-outgoing ]; then
    printf '%s' "$value" > "$dir/outgoing"
    printf lab-return | xclip -selection clipboard -i
    touch "$dir/returned"
    exit 0
   fi
   i=$((i + 1)); sleep 0.2
  done
  exit 1
  ;;
 verify)
  grep -qxF 'stock keyboard check' "$dir/input"
  grep -qxF 'second line' "$dir/input"
  grep -qxF 'third line' "$dir/input"
  test "$(cat "$dir/outgoing")" = lab-outgoing
  test -f "$dir/returned"
  printf '%s\n' 'PASS passive keyboard, application paste and bidirectional stock clipboard'
  ;;
 stop)
  if [ -f "$dir/window.pid" ]; then
   pid=$(cat "$dir/window.pid")
   if [ -r "/proc/$pid/cmdline" ] && tr '\000' ' ' < "/proc/$pid/cmdline" | grep -q 'GuacStockPassive'; then kill "$pid"; fi
  fi
  ;;
 *) exit 2;;
esac
