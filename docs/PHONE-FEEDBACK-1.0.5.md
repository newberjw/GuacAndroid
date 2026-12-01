# 1.0.5 phone-feedback candidate

Historical report. The subsequent [1.0.6 typing pass](TYPING-FOCUS-1.0.6.md) corrects the typing-view tests and documents limited experimental pixel tracking; the results below remain evidence for 1.0.5 only.

This incremental pass preserves the existing package and signer, dark/teal five-tab UI, stock Apache Guacamole 1.6.0 integration, encrypted account storage and background session model. WebSocket remains the only implemented tunnel. Printing and microphone capture are outside this pass.

## Behavior and limits

Show Keyboard anchors the last remote left click during viewport changes, including keyboard space and rotation. Manual pan or zoom cancels that anchor; another Show Keyboard action reapplies it. Fit, Fill Height and Actual Size remain explicit modes. This is a viewing aid, not remote field detection or caret tracking: ordinary stock display/mouse instructions do not supply a reliable generic insertion-caret rectangle. Long text, multiline navigation and remote reflow may require manual panning.

Two-finger trackpad taps use the official helper's supported 550 ms timing and 12 CSS-pixel movement limit. Single-finger tap timing is unchanged. Scroll/pinch intent suppresses clicks through the same input path, and the two-thumb button is released immediately. Physical-thumb comfort still needs phone verification.

Modifier short taps send down/up. Long presses latch; tapping a held modifier unlatches. Existing physical-key state is respected without duplicate key events. Focus/lifecycle cleanup and an accessible Release all keys recovery action remain.

Paste reads Android plain text only on tap, transfers at most 65,536 characters in bounded UTF-8 chunks, then sends the selected paste shortcut after the stream ends and a bounded settling window. It neither chooses remote focus nor sends Enter. It refuses held keys and handles available acknowledgements and early/late rejection codes. Stock VNC 1.6.0 sends no clipboard acknowledgements; those submissions are explicitly labeled unacknowledged. Neither submission nor a stream acknowledgement proves that the target application accepted a paste shortcut. Copy from remote requires a completed server-sent clipboard stream, including an explicitly received empty value. It cannot fetch clipboard content that the server has not sent.

Audio diagnostics count offered streams, unsupported formats, chunks and bytes, and distinguish waiting, suspended, muted and failed playback. These contain no recorded content. Receiving bytes/scheduling PCM does not establish audible speaker output or correct device routing.

Session → Files accepts server-initiated downloads and browses advertised Guacamole filesystem objects. Save/CreateDocument and OpenDocument grant access only to explicitly selected documents. One transfer runs at a time with acknowledged chunks, a 60-second inactivity timeout and a 2 GiB limit; directory listings are limited to 64 KiB/256 entries. Uploads use unique filenames, reject already-listed collisions, and require a server-advertised filesystem. Server permission errors remain authoritative. Cancelled downloads request deletion of the newly created partial document; providers may refuse cleanup. Partial remote uploads can remain because stock stream cancellation does not provide a generic delete/rollback operation.

Protocol references: [official Guacamole 1.6.0 VNC clipboard implementation](https://github.com/apache/guacamole-server/blob/1.6.0/src/protocols/vnc/clipboard.c), [filesystem object API](https://guacamole.apache.org/doc/1.6.0/guacamole-common-js/Guacamole.Object.html), and [touchpad settings](https://guacamole.apache.org/doc/1.6.0/guacamole-common-js/Guacamole.Mouse.Touchpad.html). The bundled upstream JavaScript remains unchanged.

## Validation

December 1, 2026, on the restored Windows machine and existing managed API 37 emulator:

| Check | Result |
|---|---|
| Offline JVM / JavaScript | 30 / 61 passed |
| Release lint | 0 errors, 24 warnings, 3 hints |
| Emulator regressions | 14 classes passed, including the new phone-feedback/SAF test; focused reruns corrected obsolete modifier expectations and accessibility navigation |
| Stock 1.6.0 RDP / interactive VNC | Authentication, direct connection browsing, input, saved-password login and disconnect-to-authenticated-Connections passed |
| Stock clipboard | Both directions passed; 1,064 bytes of multiline text were pasted into an already-focused disposable application and verified by SHA-256 |
| Keyboard / input | Confirmed remote click remained visible on keyboard opening at custom zoom; manual pan, long/multiline input, arrows, rotation, modifier taps/latches/combinations/cancellation, and single-tunnel behavior passed |
| View modes / background | Existing Fit/Fill/Actual/custom, pointer/scroll/pinch, background/task recreation and explicit disconnect regressions passed |
| Native file transfer | Android save/open pickers, 2 MiB download and upload with matching hashes, cancellation and stale-picker guards passed against a synthetic protocol peer |
| Stock file transfer | NOT TESTED end-to-end: the existing authorized lab connections advertise no filesystems or download source; server configuration was preserved |
| Audio | Real WebView accepted known synthetic PCM, ran its AudioContext and muted/unmuted gain. Stock lab RDP offered one stream with no data; VNC offered none. The lab desktop lacks PulseAudio/XRDP audio support. Real sound-producing RDP and ordinary-browser/speaker comparison remain unverified |
| In-place upgrade | Original-signer 1.0.4 → 1.0.5 emulator upgrade passed; existing profile and encrypted password remained readable, and all six preference-file hashes were unchanged |
| Preservation | Original 1.0.4 APK, signing identity, source history, newer Studio daemon configuration and both existing AVD snapshots retained |

Synthetic file/audio success is not stock-server end-to-end success. Physical phone touch feel, remote caret-following (unavailable generically), production Cloudflare, audible output routing and real server file capability/restriction combinations remain on the checklist. The private report retains exact build hashes and sanitized test evidence.

## Targeted phone checklist

- Upgrade over the existing app without uninstalling; confirm server profiles, saved encrypted sign-in, display/input preferences and Cloudflare authorization remain usable.
- At fixed 1920×1080 and automatic resolution, click Firefox's address bar at custom zoom, open/close the keyboard, type long and multiline text, move the caret with arrows, pan manually and rotate. The last click should stay visible on opening; no generic caret tracking is claimed.
- Check Fit, Fill Height, Actual Size, custom zoom and pointer alignment. Test staggered thumb contact/release, small jitter, double taps, drag lock, scrolling and pinching; report the physical feel.
- Tap Ctrl/Alt/Shift/Super, then long-press to latch combinations and tap to release. Check physical-keyboard overlap, cancelled long-presses, app switching and disconnect.
- Focus a disposable text editor. Paste short/long Unicode text with its supported shortcut; verify no surprise click/Enter. Copy remotely and use Copy from remote. Check restrictions, empty received text and held-modifier feedback.
- Play a known sound on an authorized audio-capable remote desktop. Compare the same connection in the ordinary Guacamole browser; inspect offered/chunk/byte counters, mute, background/resume, media volume and output routing.
- Where a stock connection already exposes file transfer, save a small and large file, compare hashes, cancel midway, browse directories and upload a document. Check unique remote naming and permission errors. Do not enable server capabilities merely to satisfy this checklist.
- Disconnect must return to authenticated Connections. Home/resume should retain the same tunnel; explicit reconnect may create a new remote session.

No phone installation, push or publication was performed by this pass. Production trust is unchanged; isolated verification uses the separate ReleaseCheck package.
