# Experimental caret responsiveness — 1.0.10 (23)

This candidate reduces measured capture cost and improves recovery after editing a
long field. **Generic continuous caret tracking is still unfinished, session-only and
off by default.** Working keyboard-opening zoom and keyboard-open navigation remain.
Physical-phone responsiveness has not been established by these emulator results.

The silent December 2 phone recording shows partial first-field following, followed
by loss in another field. No spoken feedback was inferred. Manual navigation after
the loss was not counted as tracking, and the disconnect dialog was not treated as
evidence of the following screen.

## Changes

- For an opaque, untransformed single display layer, copy only the search rectangle
  into a private canvas prepared for readback. Do not read the official renderer's
  large backing canvas directly. The existing multilayer compositor remains intact.
- After established evidence disappears during input, retry the original field area
  when it lies outside the current search rectangle. Discard temporal evidence when
  switching regions and require fresh detection before moving the view. The click
  is a search seed, never proof of a caret location.
- Give fresh acquisition a bounded opportunity after reopening or resuming. Idle
  rotation cannot trigger region switching. Reopening searches the latest observed
  area without averaging it toward an obsolete click.

No detector classification thresholds, official rendering/protocol code, remote
resolution policy, authentication, input ownership, transfer behavior or permissions
changed. Manual navigation retains precedence. Obsolete callbacks are invalidated.
All pixel analysis stays in transient local memory; no text, screenshots or reference
coordinates enter production detection.

The implementation uses existing Canvas 2D operations and the readback hint defined
by the [HTML standard](https://html.spec.whatwg.org/dev/canvas.html). It adds no worker
or new WebView API dependency. This pass tested WebView 145 on the managed emulator;
older supported devices and physical GPU behavior still need verification.

## Measured results

Matched observer-free Firefox runs used fixed 1920×1080, Fill height, the same
133-character disposable input, a 2.5-second acquisition opportunity and a requested
110 ms cadence. Both versions acquired and updated the view (85 versus 82/91 paints).
These are synchronous WebView timings, not CPU utilization or battery measurements;
independent accuracy measurements are separate.

| Metric | Unchanged 1.0.9 | 1.0.10 | 1.0.10 repeat |
|---|---:|---:|---:|
| Total synchronous tracker work | 4,915 ms | 2,283 ms | 2,419 ms |
| Total capture cost | 4,262 ms | 1,688 ms | 1,770 ms |
| Capture median / p95 / max | 32.2 / 61.3 / 77.5 ms | 7.2 / 31.6 / 43.0 ms | 7.1 / 25.5 / 36.6 ms |
| Native-to-WebView queue median / p95 / max | 1 / 57 / 95 ms | 1 / 8 / 41 ms | 1 / 14 / 33 ms |

Tracking-off queue median/p95/max remained 1/1/3 ms. Total work fell 51–54%, primarily
through readback. Earlier cheaper immediate-entry runs never acquired and are excluded
from this sustained-work comparison. One separate run with scalar remote timing probes
hit an **826 ms readback stall**; its repeat did not. That unresolved tail remains
evidence against claiming phone lag fixed.

Independent ordinary-theme real-application references measured rendered caret
geometry, never the last click. Missing/ambiguous observations are inconclusive.
The centering threshold remains two CSS pixels.

| Real lab case | Tracked and centered / measurable | Offscreen |
|---|---:|---:|
| Firefox address bar, ordinary cadence | 215/226 | 0 |
| Multiline wrapping, repeated extended sequence | 124/134 | 0 |
| Second wide field | 250/251 | 0 |
| Same field after clearing | 62/70 | 8 |
| Keyboard reopened, continued typing | 27/31 | 1 |
| Rotation, continued typing | 28/28 | 0 |
| Automatic sizing/custom zoom repeat | 148/168 | 17 |

The unchanged 1.0.9 wide-field run stayed lost after clearing: 0/69 tracked-centered,
then 0/31 after reopening and 0/27 after rotation. The candidate's recovery is real
but delayed. Early clearing samples still showed a stale target about 1,489 remote
pixels from the new caret. This is not a claim of zero wrong or stale targets.

The ordinary second-field click worked in both versions in the lab. Therefore the
phone's exact second-field failure is **not diagnosed as fixed**. Initial acquisition
took about 1.12 seconds in the ordinary address bar; reopening the wide field took
about 1.51 seconds. Successful-update latency alone excludes those losses.

Immediate fast address-bar entry failed to acquire in both versions in this setup.
Automatic sizing had one complete acquisition failure before the partial successful
repeat above. A bounded stroke search rejected an overly busy region in the failed
run; the reason that initial region differed is not fully isolated. Increasing its
budget or weakening confidence was not accepted as a fix. Fast extended fields also
retain offscreen and missing-reference observations.

## Validation and remaining scope

The offline suite passed 30 JVM and 89 JavaScript tests; lint reported zero errors,
24 warnings and three hints. Focused tests cover cropped capture, stale-region recovery,
fresh acquisition grace, manual ownership and stale callbacks. Private evidence retains
failed runs and separate performance/reference measurements.

All 14 selected native regression classes passed, including keyboard navigation,
trackpad, modifiers, background, password/overlay and viewport checks. The mixed transfer
test completed both 2 MiB directions with matching hashes. Stock RDP/VNC, application
paste, bidirectional clipboard, saved login and disconnect-to-Connections passed.
Stock/viewport runner corrections retained actual byte/resolution assertions; failures
and their diagnoses remain in the private evidence.

The normal original-signer 1.0.9→1.0.10 upgrade preserved all six preference-file hashes
and readable encrypted credentials. The non-debuggable release uses the original
application ID and certificate. Test references/measurement code are absent from it.
No real Windows `RDP Test` connection or phone was tested in this pass. A real-server
profile/sign-in is required in the normal emulator app before that authorized test.
No production server, connection settings or signing identity changed.

## Phone checklist

1. Compare the same disposable field with following off and on. Check keyboard-opening
   magnification and perceived input lag at both slow and fast typing rates.
2. Type past the visible width, change fields, clear text, then type again. Distinguish
   continuous centering from delayed reacquisition; note any wrong-target jump.
3. With the keyboard open, move/click the pointer, scroll, pan and pinch. Resume typing,
   close/reopen the keyboard and rotate. Check that manual control wins.
4. Verify saved login, background/resume and disconnect returning to Connections.
   Use ordinary supported viewing modes; leave following off when it becomes unreliable.
