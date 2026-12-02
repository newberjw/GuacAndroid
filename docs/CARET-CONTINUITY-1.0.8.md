# 1.0.8 experimental caret continuity

Continuous caret following is improved in measured disposable Firefox cases, but
**the complete requirement remains unfinished**. Pixel detection remains session-only,
experimental and **off by default**. Keyboard-opening zoom and 1.0.7 navigation ownership
are preserved. This is not generic remote text-field detection.

## What changed

The previous detector needed stationary blinking before acquisition. Immediate moving
bars failed 25/25 samples. Its ink-erasure assumption also failed when a newly typed
glyph replaced the old caret pixels. Repeated repainting of a rectangle could be
mistaken for blinking even without alternating stroke/background states.

The prototype separates initial acquisition from continued tracking. It links unique
disappearing/appearing complete strokes across consecutive rendered images, allowing
acquisition while typing and replacement of old caret ink by shorter glyphs. There is
no left/right preference, character-count prediction, mouse-coordinate target or
reference-color hint. Equal-height competing stems remain ambiguous. Blink acquisition
now requires coherent reversal between two levels rather than repeated bounding boxes.

Analysis follows completed Guacamole display updates, coalesced to at most 30 samples
per second. It does not repeatedly analyze unchanged
images. Lost blink evidence expires even without another display update. A simple,
untransformed root layer can be read directly; transformed/nested layers retain the
bounded compositor. The separate mouse layer is excluded. Candidate enumeration and
pixel storage stay bounded and ephemeral.

Manual pointer movement, scroll, pan and pinch retain ownership. A new click resets
the search. Typing permits a fresh pixel search but cannot jump to an old click.
No remote resolution, reconnect, tunnel, Android input-focus, gesture or modifier
implementation was changed. The official client/rendering/protocol bundle is unchanged.

## Corrected measurement

The old strict-magenta reference missed many real carets: the source caret could be
visible while received WebP pixels no longer matched its exact RGB test. Comparing
completed frames did not remove this problem. Full-display reference reads also
affected production readback timing, so observer-free runs are required.

The new **test-only** reference queries Gecko's actual selected offset and insertion
rectangle in the disposable browser, then checks source X11 pixels and received display
pixels. No text is returned. Source references and Guacamole sync timestamps share the
private lab's monotonic clock; wall-clock offsets are not used for alignment. Only
stable bracketing references with matching rendered stroke evidence are measured.
Transitions, absent pixels, gaps and ambiguous observations remain inconclusive.
Ordinary themes use actual queried rectangles plus stroke contrast; the controlled
magenta theme additionally identifies color distortion.

Reference coordinates, colors, test-browser APIs and instrumentation are absent from
production detection. Images and coordinates remain in bounded RAM and are discarded.
Reports contain numerical aggregates, never screenshots or entered text. The reference
is not a production companion and is never connected to a user's server.

## Validation status

Selected-candidate observations during entry (independent samples taken after completed
frames; centered means within two CSS pixels):

| Disposable application / phase | Measurable / sampled | Centered | Offscreen |
|---|---:|---:|---:|
| Ordinary Firefox address bar, fixed 1920×1080 / Fill | 170 / 182 | 156 | 0 |
| Same address bar, requested 35 ms input cadence | 42 / 81 | 36 | 3 |
| Address bar, custom zoom with automatic remote sizing | 171 / 181 | 155 | 8 |
| Native multiline textarea, Actual size, wrapping | 130 / 134 | 124 | 1 |
| Textarea Backspace/arrows/Home/End/Enter | 9 / 9 | 9 | 0 |
| Typing resumed after manual navigation | 41 / 41 | 37 | 2 |
| Second, larger-font dark field | 85 / 85 | 58 | 0 |

The first address-bar run measured 80 distinct positions, 70 centered; the textarea
measured 123, 118 centered. First measured centering took about 1.12 s and 0.85 s
respectively. These are genuine moving-caret improvements, not click-anchor assertions,
but include acquisition failures. Fast-typing coverage is incomplete: 39/81 samples
were inconclusive. Actual requested 110/35 ms input cadences averaged 112.5/38.6 ms;
the 100 ms reference timer reached a 159.5 ms maximum interval in the ordinary run.

For independently measurable successful viewport updates, rendered-frame-to-centering
latency was median/p95 34.9/60.0 ms in the address bar and 43.5/58.3 ms in the textarea.
These conditional timings exclude acquisition/loss and do not establish continuous
acceptance. One textarea sample selected a pattern about **401 remote pixels away**
from the independently measured caret during acquisition. Its exact cause is unresolved.
Other fast-typing mismatches were smaller; they cannot be claimed as zero false targets.
Reopening and rotation failed to recover reliably in the second-field sequence.

Observer-free measurement used about 3.93 s of synchronous WebView tick time over a
roughly 17 s run, including 0.67 s in the detector itself; maximum tick 57.1 ms. Much of
the difference is pixel-readback time. This is thread occupancy, not CPU-utilization or
battery measurement. An extra scheduling delay reduced that cost modestly but degraded
tracking and was reverted. The default-disabled path does not perform pixel analysis.

Offline validation passed 30 JVM tests and 78 JavaScript tests; lint reported zero errors,
24 warnings and three hints. Six native classes passed: KeyboardNavigation, CaretTyping,
TrackpadGesture, BackgroundSession, VncChallenge and InvalidPointer. The stock lab test
passed RDP/VNC login, keyboard, bidirectional clipboard, saved login and disconnect.
The mixed PhoneFeedback class reached its input/modifier checks but failed later in
document-picker transfer stages on both attempts (download first, upload on retry).
The cause is unestablished; file-transfer code was not changed, and that class is not
reported as passed.

The original-signer emulator upgrade from 1.0.7/20 to 1.0.8/21 preserved all six existing
preference-file hashes. The existing profile and encrypted password remained readable
before and after installation. No uninstall, data clear or phone installation occurred.

Candidate: `Builds/GuacAndroid-1.0.8-21-release.apk`, package `dev.guacandroid`.
SHA-256: `2E4C7553B2F8675276FB0617EEBF434BDBDC37852BB611F9C48D1BBFB1E742C2`.
Certificate SHA-256: `C527D0EAFE4272C0E9C90903A49A8B179A83BE718CD0262F3357343A2187062F`.

The private December 2 handoff records final regression, signing and upgrade evidence.
Earlier exploratory results remain separate. Runner completion and synthetic success
are not caret-following acceptance. No generic success or default enablement is claimed.

Known limits include initial acquisition delay, recovery after manual navigation,
switching fields/themes, ambiguous repainting, search-region limits and incomplete fast
typing measurements. A caret-shaped animation can produce identical pixels to a real
caret; this approach cannot prove semantic identity in arbitrary applications. Native
editor/terminal continuous success and physical-phone behavior are not established.
Do not enable normal-use tracking based on isolated centered screenshots.

## Focused phone checks

1. With the experiment off, verify the existing opening zoom and keyboard-open pointer,
   click, scroll, pan and pinch behavior.
2. If explicitly evaluating the experiment, use a disposable Firefox address bar and
   multiline textarea. Type immediately and continuously; check the actual insertion
   caret, wrapping, deletion, arrows and Home/End, including the acquisition delay.
3. Navigate manually with the keyboard open, then resume typing and change fields.
   Check that manual control wins and that lost/ambiguous status is honest. Field
   switching and recovery remain limitations, not claimed successes.
4. Close/reopen the keyboard, rotate, and try automatic sizing separately. Stop the
   experiment if it follows a glyph or another pattern. Check background/resume and
   disconnect-to-Connections. No phone installation was performed by this pass.

Earlier behavior and evidence: [1.0.7 navigation](TYPING-NAVIGATION-1.0.7.md).

The managed emulator and five lab containers were gracefully stopped after validation.
Prior APKs, snapshots and signing material are preserved. Nothing was pushed or published.
