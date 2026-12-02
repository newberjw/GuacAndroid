# Independent real-caret assessment

These files belong only to a disposable Firefox profile in the authorized lab. `user.js` enables the included `chrome/userChrome.css`, which colors the native address-bar caret magenta. `fields.html` supplies ordinary native textarea/input controls with the same test color, different font sizes and a dark second field. No JavaScript simulates caret motion.

`Test-CaretLab.ps1 -Continuous` enables a test-only WebView oracle during individual native IME commits. It samples composed display pixels in memory, identifies a unique magenta vertical bar, and records only counts and center-error aggregates. The production detector receives no oracle parameters or results. Missing/ambiguous samples are unavailable, not successes. After entry, a separate temporal oracle measures settled blinking pixels.

The assessment deliberately reports failed tracking rather than making its runner's completion equivalent to feature acceptance. See `docs/TYPING-NAVIGATION-1.0.7.md`. The oracle and altered caret color impose test limitations; retain ordinary-theme and physical-phone verification separately. Never use these profile changes or fixtures on production services, and never save captured pixels or typed text in reports.

## Frame-aligned reference (December 2)

The strict-color method above is historical. Lossy WebP updates can change the real
caret's RGB values; absence from that mask does not establish absence from the stream.
The current `-Measurement -GeckoReference` path independently queries Gecko's actual
selection offset and `QUERY_CARET_RECT`. It does not estimate position from typed
characters or pass coordinates into `GuacCaret` / `GuacTyping`.

`firefox-reference.py` uses the disposable browser's built-in Marionette test API.
`x11_reference.py` reads a tiny source-image region through the owned container's
existing X11 Unix socket. No browser/desktop pixels or entered text are written to
disk or exported from the lab. Only transient coordinates/visibility and aggregate
counters reach the test-only loopback TLS bridge. The established ReleaseCheck lab
CA is used normally; production trust is unchanged.

Use only the existing isolated `GuacAndroidLab` target. Launch its disposable Firefox
profile with `--marionette` and `MOZ_REMOTE_ALLOW_SYSTEM_ACCESS=1`; this permission is
solely for the reference browser, never a user's browser. No Marionette port is
published from the container. Python runs in the existing private WSL distro; no
packages, extensions or companion services are installed in the target. The bridge
derives this checkout's WSL path, binds Windows loopback port 8786, and exits on the
runner's cleanup signal or its bounded timeout. It must not run alongside the separate
protocol fixture that uses the same port.

Example from the source directory after focusing the disposable Firefox window:

```powershell
. .\Test-CaretLab.ps1 -Application browser -ViewMode fill -ClickX 250 -ClickY 84 `
  -Measurement -GeckoReference -Ordinary -SampleMode roi -Immediate -Tag caret-review
```

For the existing native `fields.html`, use `-Application textarea -ClickX 100 -ClickY 200`
and `-SampleMode full`. `-Extended` additionally exercises editing, manual navigation,
resumed entry, the second field, keyboard reopening and rotation. Only disposable field
contents are cleared for a repeatable initial state. `-KeyDelay 35` requests fast typing;
actual input and sample intervals are measured, not assumed. `-Automatic` preserves the
application's existing automatic sizing behavior. Use a unique `-Tag` for each run.

The test uses the source kernel's monotonic timestamp, also used by guacd's sync
instructions. A source query on either side of a frame must agree on the actual caret
rectangle; changing geometry, timing gaps or absent matching source/rendered strokes
are inconclusive. Results separately count completed-frame, delayed, timer and
tracker-triggered observations. The last group measures rendered-frame-to-centering
time only for independently measurable successful updates; it excludes acquisition
and loss and must never be presented as overall acceptance.

`-Measurement -SampleMode none` disables reference image scans. Compare it with the
measured run: reference readback itself can change GPU synchronization and production
tick cost. Timings are WebView thread occupancy on this emulator, not a physical-phone
battery/CPU benchmark. No screenshot, video or typed-text evidence is saved. Numeric
reports go to ignored `app/build/reports/caret/`; missing measurements are not successes.

## Responsiveness comparisons

Use `-Measurement -SampleMode none -Immediate` for the primary observer-free comparison,
with and without `-TrackingOff`, keeping the application, input cadence, resolution and
view mode identical. This records native-to-WebView queue delay, event-loop lateness,
capture, readback, copy, detection and view-call durations separately. Quantiles and
actual intervals are emitted by `summarize.cjs`. They are synchronous wall-clock costs,
not CPU utilization. A pixel-equivalence check runs only after the measurement ends.

`-Performance` adds a separate, lightweight disposable-browser timing reference. It
records trusted input-event sequence/timing and the next animation-frame opportunity;
it never returns text, selection coordinates or pixels. Fresh request/reply clock
alignment retains its uncertainty. The next changed Guacamole frame is only a candidate
update associated with an input event, not proof of the exact glyph or screen presentation.
Do not mix these runs with the primary observer-free measurements. Early reports with
mismatched event counts or impossible clock-aligned latencies are invalid for delivery
claims and must remain identified as such.

`-Baseline109` injects the exact committed 1.0.9 caret/typing classes into the isolated
test runner. It does not downgrade either application. The native transport and renderer
are unchanged for this comparison, but this remains tracker isolation, not a complete
old-APK regression run. `-CaptureMode crop` is a test-only strategy override for the
historical tracker. Neither option, the reference, nor measurement scripts are in the
normal APK. Temporary historical code and lab authentication files are removed on exit.

Recovery intervals are bounds between independently measurable observations. Gaps in
reference evidence are explicitly flagged. A successful post-frame update or a completed
assessment runner does not establish acquisition, uninterrupted tracking or acceptance.

After caret assessments, do not assume Firefox has returned focus to the historical
stock test terminal. With the ReleaseCheck app/test APKs installed, `Test-StockPassive.ps1`
starts an explicitly named passive text sink in the owned lab container and runs the
stock RDP/VNC/clipboard test. Keyboard text is never executed as shell input. The helper
checks only synthetic bytes and controls the lab clipboard through the host. It closes
its own window and removes temporary Android authentication files in `finally`.
