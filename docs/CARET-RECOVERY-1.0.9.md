# 1.0.9 experimental caret recovery

This is a compatible experimental candidate, versionCode 22. **Continuous caret
tracking remains unfinished and off by default.** Keyboard-opening zoom, keyboard-open
navigation, the five-tab interface and the official Guacamole renderer are preserved.
No server component, permission, authentication, audio or transfer feature was added.

The tracker now has a separate acquisition path for a stationary caret surrounded by
horizontally scrolling text. It requires two independent observations of a unique pixel
translation around the same visible stroke, including both drawn and erased ink.
Uncertain frames do not count as evidence. Competing candidates, changed stroke geometry
or expired observations cancel the hypothesis. There is no rightmost-bar rule, text
recognition, character-count estimate, special production color or application API.

Historical blink rectangles need current pixel evidence before reacquisition. An
unrelated moving stroke cannot take over an established target just because it moved
twice elsewhere. Closing the keyboard retains a search location but discards the pixel
model; another click invalidates it. Queued callbacks are invalidated on reset. If
Android restores the focused keyboard after rotation, detection rearms with fresh
evidence while preserving deliberate manual control.

After acquisition, the capture region can shrink vertically from 384 to 192 remote
pixels. Overlapping image history is rebased; newly exposed pixels cannot manufacture
motion. Horizontal and vertical window changes are independent. A rejected 128-pixel
experiment clipped wrapping carets, and an early coupled-axis version excluded the
field start after Select All/Delete. Neither behavior is in this candidate. Boundary-
clipped strokes are rejected. Analysis remains bounded, local, ephemeral and inactive
when disabled.

## What the measurements establish

The earlier approximately 401-pixel error was reproduced at a wrap as a previous-frame
target compared with the newly rendered caret: delta 400.5 horizontally and −22
vertically. That reproduction was update latency, not a new distant acquisition. The
original historical sample did not retain enough provenance to prove the same cause.
Reports now distinguish pre-update lag, post-frame target error, centering without an
acquired target, and actual tracked centering.

The independent disposable-Firefox reference checks Gecko's actual insertion rectangle,
source pixels and received pixels. Production receives none of these references. The
reference handles desktop-size transitions; failed reference runs remain excluded.
Rotation tests record actual Android keyboard visibility instead of injecting into a
hidden keyboard and reporting that as detector failure.

Selected real-app observations during entry, with a two-CSS-pixel centering threshold:

| Case | Independently measurable / samples | Tracked and centered | Offscreen |
|---|---:|---:|---:|
| Ordinary Firefox address bar, fixed 1920×1080 / Fill | 180 / 188 | 166 | 0 |
| Address bar, requested 35 ms cadence | 47 / 83 | 35 | 8 |
| Fast repeat | 50 / 92 | 39 | 5 |
| Address bar, custom zoom / automatic sizing | 176 / 186 | 160 | 6 |
| Multiline textarea / Actual, wrapping | 132 / 133 | 124 | 0 |
| Backspace, arrows, Home/End, Enter | 9 / 9 | 9 | 0 |
| Typing resumed after manual navigation | 41 / 41 | 37 | 2 |
| Larger-font dark field with existing text | 84 / 84 | 58 | 0 |
| Same field after Select All/Delete | 70 / 70 | 67 | 0 |
| Keyboard reopened, continued entry | 34 / 34 | 23 | 1 |
| Rotation, continued entry | 27 / 27 | 26 | 0 |

Manual navigation stayed paused, with a visible/reachable pointer and native IME focus.
The baseline comparison produced zero centered samples out of 32 after reopening.
Of the new reopened samples, 31 were centered but only 23 had an acquired target; the
other eight must not be counted as tracking success. First tracked centering took about
1.0 seconds for multiline entry, 2.9 seconds for the existing dark field, 2.0 seconds
after reopening and 0.7 seconds after rotation. Small post-frame target mismatches
remain, including one about 14.5 remote pixels after clearing/editing the field.

Observer-free tracker work measured 3.66–3.69 seconds during roughly 17-second runs,
versus 3.93 seconds for the unchanged baseline. Detection fell from about 0.71 seconds
to 0.40–0.45 seconds. Readback remained about 3.13–3.23 seconds and dominates cost;
maximum tick time did not consistently improve. These are synchronous thread timings,
not CPU utilization or battery measurements. Reference readbacks affect GPU scheduling,
so instrumented acceptance timings are not a substitute for observer-free profiling.

Fast entry, new-field acquisition, ambiguous stems/animations and recovery still have
gaps. Missing reference samples are inconclusive. An animation can be pixel-identical
to a caret. Native Windows editor/terminal behavior and physical-phone responsiveness
are unverified; a saved real-server profile was unavailable on the managed emulator.
This candidate does not establish generic text-field detection or always-centered carets.

Validation passed 30 JVM tests, 86 JavaScript tests, seven native regression classes,
and stock RDP/VNC, clipboard, saved-login and disconnect checks. Release lint reported
0 errors, 24 warnings and 3 hints. The original-signer in-place upgrade preserved all
six existing preference-file hashes and readable encrypted credentials.

The transfer regression reproduced as a fixed 45-second test deadline expiring while
bytes were still advancing, only 8 KiB short of completion. Progress-aware, bounded
waiting was verified with both 2 MiB transfers completing with matching hashes under
a deliberately slow peer (about 119/118 seconds). No production transfer code changed;
the underlying variability in per-chunk latency remains unisolated. Test-reference
assets are absent from the normal APK.

## Phone verification

- On an authorized disposable desktop, enable experimental tracking for that session;
  test an address bar, multiline editor and horizontally scrolling field. Watch both
  caret centering and the tracking/searching state during continuous entry.
- Keep the keyboard open while moving/clicking the mouse, scrolling, panning and pinching;
  then type in another field. The view must not fight manual navigation.
- Exercise Select All/Delete, Home/End, wrapping, keyboard close/reopen and rotation.
  Record delays or wrong-target jumps. Leave detection disabled if it follows a false
  target. Ordinary zoom/navigation remain available with the experiment disabled.

The private December 2 caret-recovery report contains build, signer, in-place-upgrade,
native regression, transfer investigation and complete numeric evidence details.
