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

`-Baseline111` similarly selects the unchanged 1.0.11 tracker at `3a815b1` for a
same-VM comparison with 1.0.12. This isolates tracker behavior, not a full APK downgrade.

Recovery intervals are bounds between independently measurable observations. Gaps in
reference evidence are explicitly flagged. A successful post-frame update or a completed
assessment runner does not establish acquisition, uninterrupted tracking or acceptance.

After caret assessments, do not assume Firefox has returned focus to the historical
stock test terminal. With the ReleaseCheck app/test APKs installed, `Test-StockPassive.ps1`
starts an explicitly named passive text sink in the owned lab container and runs the
stock RDP/VNC/clipboard test. Keyboard text is never executed as shell input. The helper
checks only synthetic bytes and controls the lab clipboard through the host. It closes
its own window and removes temporary Android authentication files in `finally`.

## Resumption and cursor-shape assessments

`-Baseline110` substitutes the exact 2e7de3ea3a3d86dc7a3fd9acfaa525b8fa86952d tracker
methods on the current native renderer. Instrumentation asserts the returned commit and
records a `baseline <commit>` line; a copied historical file alone is not evidence that
it executed. Earlier runs in this pass labeled baseline110 lacked that flag and are
invalid historical comparisons; retain them only as candidate variability evidence.
`-PanRecovery` adds short and ten-second pans,
an intentional zoom change, modifier-only taps and resumed native IME input. It asserts
zoom/focus preservation; independently measured position counts still decide whether
recovery worked. `-TextRepeats 21 -KeyDelay 35 -Immediate` extends entry to 399 characters
without the earlier 2.5-second acquisition opportunity.

The instrumentation-only native transport probe records arrival counts, message sizes,
arrival intervals and main-thread dispatch delay while the initial typing phase runs.
It forwards the original callback unchanged, retains no payload and restores the callback
on exit. Native input queue/commit costs are separate from WebView queue costs. Phase
timings keep idle/settled samples out of active-input comparisons. First-centered timing
relative to a phase is distinct from timing relative to the first measurable sample.

`terminal-passive.sh` launches only a disposable xterm whose input reaches `cat`, never
a command shell. Per-window `+bc`, `-ah`, and `-uc`/`+uc` select nonblinking, solid
underline/block cases using the [documented xterm options](https://www.invisible-island.net/xterm/manpage/xterm.html).
`-Application terminal -Measurement -OracleShape block` (or `underline`) uses a unique
test-colored component independently of production detection. Bounds, colors, fill,
contrast and shape diagnostics exist only in the test APK. No test parameter reaches
the production detector. Default-focus and solid-cursor runs must remain distinguished.

`-OrdinaryTerminal` is a separate reference experiment for the specified 14-point
DejaVu Sans Mono terminal: it uses actual window bounds and the independently calibrated
23-pixel cell height to distinguish a white block from shorter glyphs. White foreground
components can merge or exhaust the reference budget; report those samples as unavailable.
It is not a generic white-caret oracle or a production feature.

Cache test configuration outside pixel loops. A trial Window-property lookup per pixel
introduced hundreds of milliseconds of observer work; its results are retained separately.
Full-image references still impose overhead after that correction. Use `-SampleMode none`
without `-GeckoReference` or `-Performance` for the primary performance comparison, and
run scalar `-Performance` probes separately. No-pixel-reference timings alone do not prove
that acquired coordinates were correct. Do not count assessment completion as acceptance.
