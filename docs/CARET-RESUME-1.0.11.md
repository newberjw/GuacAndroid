# Experimental caret resumption — 1.0.11 (24)

This update improves solid-caret acquisition and refines resumption after manual
navigation. It preserves 1.0.10's cropped readback, keyboard-opening zoom and keyboard-open
navigation. **Following remains experimental, session-only and OFF by default.** Generic
caret tracking and further physical-phone responsiveness improvement are not established.

## Changes

Manual navigation previously discarded the detector repeatedly. Pan/zoom controls can
also suspend viewing geometry before the next tracker tick. Both paths now retain an
untrusted last-confirmed description/search location for at most 30 seconds. Resuming
input schedules a fresh image baseline after key delivery and requires real pixel motion
before restoring a target. It preserves chosen zoom, sends no remote click and does not
change focus. Active gestures retain control. Modifier-only taps, including AltGr and
ModeChange, do not resume following. Field changes, resizing, close, background/session
replacement invalidate stale evidence and callbacks.

A retained description bounds the search instead of expanding across old text and
exhausting the candidate budget. Lost-region recovery can visit neighboring areas of
the last observed text line, one bounded read at a time. Search locations never pan the
view. Brief blink gaps can retain a scroll hypothesis, but reappearance alone is not
new movement evidence. Already-scrolling-field resumption remains unreliable.

Solid wider bars, blocks and underlines now participate in unique temporal movement
matching without preparatory blinks. Full-height block columns avoid fragmentation
beside a similar-tone glyph fringe. Equal candidates remain ambiguous; a static matching
glyph is not enough. Hollow, inverted, low-contrast and arbitrary styled carets are not
generically supported. A caret-shaped animation can be indistinguishable from a caret.

Analysis remains cropped and local. Completed frames coalesce; recent input gets a short
quiet window and costly samples delay subsequent analysis. A synchronous GPU read itself
cannot be interrupted. No renderer/protocol replacement, companion, OCR, server changes,
new permissions, resolution changes or additional tunnel was introduced.

## Verified real-application results

These samples were taken during actual continuous entry in the isolated lab, not only
after typing stopped. The historical tracker was loaded from the exact 1.0.10 commit
and verified by instrumentation. Reference coordinates/colors never enter production.
Ordinary Firefox uses independent Gecko geometry plus source/received pixels; terminal
references use a controlled color or independently bounded white-cursor geometry.
Centered means within two CSS pixels. Missing reference evidence is inconclusive.

| Case | 1.0.10 centered / measurable (offscreen) | 1.0.11 centered / measurable (offscreen) |
|---|---:|---:|
| Textarea, short-pan resume | 63/65 (2) | 66/66 (0) |
| Textarea, ten-second pan resume | 64/66 (2) | 66/66 (0) |
| Immediate fast Firefox address bar | 235/245 (6) | 232/243 (9) |
| Long scrolling field, typing | 139/240 (0) | 118/218 (0) |
| Solid block, controlled terminal color | 0/81 (54) | 65/79 (4) |
| Solid underline, controlled terminal color | 0/82 (55) | 66/80 (7) |
| Solid block, ordinary white terminal cursor | 0/82 (52) | 60/83 (3) |

First centered samples after short/long pans were 330/322 ms baseline versus 107/117 ms
candidate. Another candidate repeat took 110/326 ms, so this is a modest observed gain,
not guaranteed instant recovery. Zoom and keyboard focus were preserved. Earlier runs
mislabeled as 1.0.10 did not actually load its code; their claimed 0/66 baseline failure
is withdrawn. Those runs and the harness correction are retained in private evidence.

Fast address-bar acquisition remained slow: about 2.57 seconds baseline versus 3.18
seconds candidate. Its measurable counts were 245/280 and 243/288 sampled respectively.
The wide field sampled 292/270 frames, respectively; after panning in that already-scrolling
field both versions failed to recenter. Candidate short/long resumes were 0/63 and 0/65,
all offscreen. Automatic sizing remained weak: 41/49 measurable samples centered out of
103, three offscreen, first centered at 2.23 seconds.

Solid-caret gains do not establish general styled-caret reliability. Underline wrapping
still produced a stale target about 968 remote pixels from the actual cursor. The final
white block run had four mismatches up to 11 pixels and multiple acquisition/loss cycles;
its one fragmented sample is inconclusive. Earlier white-block candidate repetitions
were worse. Multiline editing, second fields, clearing, reopen and rotation were exercised,
but clearing/recovery failures remain. The detector must remain opt-in.

## Responsiveness and measurement limits

Verified matched runs: 399 characters, requested 35 ms cadence, fixed1920×1080/Fill,
immediate entry, no pixel or remote timing observer. Values below cover typing and are
synchronous wall time, not CPU utilization. Both ON runs acquired targets.

| Metric (ms) | Following off | 1.0.10 on | 1.0.11 on |
|---|---:|---:|---:|
| Total tracker work | 6 | 3743 | 3775 |
| Total cropped readback | 0 | 2901 | 2859 |
| Readback median / p95 / max | — | 8.5 / 32.9 / 43.4 | 9.3 / 33 / 64.7 |
| Native-to-Web queue median / p95 / max | 1 / 5 / 78 | 1 / 29 / 105 | 1 / 30 / 92 |
| Event-loop lateness median / p95 / max | 0 / 1.5 / 83.7 | 0.1 / 20.6 / 58.1 | 0.1 / 20.9 / 94.5 |

There is no demonstrated overall responsiveness gain: total work and queue p95 are
similar, while candidate readback/event-loop maxima are worse in this pair. Separate
candidate runs retained a 202 ms native queue outlier and 209 ms Web queue. The historical
826 ms readback stall was not reproduced or explained. Future-work backoff cannot make
a synchronous read interruptible. No evidence assigns the phone pauses to the user's
network, and no emulator result proves physical-phone responsiveness fixed.

Reference and performance runs are separate. An initial reference setup failed, and a
per-pixel Window-property lookup in a terminal observer caused avoidable stalls. These
invalid/impaired runs remain recorded; the observer was corrected. Pure performance
runs use no pixel observer. No images, typed text or private credentials are saved by
these probes. The latest phone recording was silent; no speech was inferred.

## Validation and delivery

30 JVM tests, 100 JavaScript tests and all 14 selected native classes passed. Lint:
zero errors, 24 warnings, three hints. The mixed native test completed both 2 MiB
Android document-picker transfers and verified bytes. Stock lab RDP/VNC input,
application paste, bidirectional clipboard, saved login and return to Connections passed.
Background retention, focus release, loading overlays, modifier safety, pointer/scroll/
pinch/right-click and viewport regressions passed.

The normal 1.0.10→1.0.11 upgrade used the original signer and preserved all six preference
file hashes and readable encrypted credentials. Package dev.guacandroid, code24,
non-debuggable. Production assets match source and contain no reference/test probes.
APK: `Builds/GuacAndroid-1.0.11-24-release.apk` in the existing Desktop workspace.
SHA256: `AC3D7D3CF0534892430E143FD5E4949D4919AFA20F6696482DC510945556ECFE`.
Previous APKs and the pre-existing untracked Gradle configuration remain unchanged.
The managed emulator/lab are stopped, the owned keepalive has exited, and both existing
snapshot directories remain available.

Windows RDP Test was not contacted: the normal emulator has only Upgrade fixture.
Sign in to the real Guacamole profile inside the normal emulator app, including any
Cloudflare/MFA step, before that test. Never send passwords or codes into chat.
Only RDP Test is authorized. No main-PC operation, phone installation or publication.

## Phone checklist

1. In a disposable field, enable following, pan briefly and then for ten seconds, and
   resume typing without clicking again. Check return to the current caret, chosen zoom
   and keyboard focus. Expect limitations in already-scrolling fields.
2. Compare following off/on with immediate and sustained fast input, ordinary bars,
   solid blocks and underlines. Note pauses, loss and wrong-target jumps separately.
3. Try wrapping, deletion, arrows/Home/End, field changes, light/dark styles, keyboard
   reopen and rotation. Move/click/scroll/pan/pinch while the keyboard stays open;
   manual control should win and a modifier alone should not snap the view back.
4. Check saved login, clipboard/transfers, background/resume and disconnect returning
   to Connections. Disable experimental following when the target is unreliable.
