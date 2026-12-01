# 1.0.6 typing view candidate — limited caret tracking

This is **not a completed generic remote caret-following implementation**. It improves local typing magnification/centering and includes an explicitly experimental, session-only pixel detector, **off by default**. Other application features and the original package/signing identity are preserved.

## Cause and behavior

1.0.5 called `geometry.typing(lastClick)` and used ordinary edge following. Its test asserted unchanged zoom and unchanged vertical position after text input. Those assertions did not establish moving-caret following.

Stock Guacamole 1.6.0 does not expose a generic insertion-caret rectangle. Its [Display cursor coordinates](https://guacamole.apache.org/doc/1.6.0/guacamole-common-js/Guacamole.Display.html) describe the **mouse image**, and the [protocol](https://guacamole.apache.org/doc/1.6.0/gug/guacamole-protocol.html) provides rendered display operations and input events, not application text-field semantics. The bundled official client remains unchanged.

Show Keyboard now saves the prior view, waits 280 ms after viewport/inset changes settle, magnifies the selected area, and centers it above the keyboard. It targets roughly 24 CSS pixels of text height, uses an 18-pixel fallback estimate, caps automatic magnification at 8 physical pixels per remote pixel, and never reduces an already closer view. This changes local viewing geometry only. Optional automatic remote sizing retains its existing independent debounce.

Typing mode temporarily permits up to half a viewport of extra panning at desktop edges so that edge targets can actually be centered. Closing the keyboard removes that space and restores the previous Fit/Fill/Actual/custom view unless the user deliberately adjusted it. Pan, pinch, explicit view selection or zoom suspends following. Show Keyboard resumes, searching around the current viewing center after manual adjustment. A remote click initializes a new search. Without experimental detection, this is explicitly a selected-area aid, not caret tracking.

## Experimental detector and limits

Keys → Experimental caret following enables local, ephemeral pixel analysis for the current session. It composites a bounded 768×384 remote-pixel region of visible Guacamole layers, including clipping and transforms, excluding the separate mouse layer. Unsupported translucent groups and excessive layer trees report unavailable. No screenshots, text, pixel buffers or detected coordinates are exported by the production detector. Buffers are discarded on close/pause/background/session termination.

The detector compares temporal changes, looks for repeated bar/block/underline geometry, and uses a confirmed bar's height plus neighboring contrast to follow a unique nearby changed bar. It does not infer movement from character counts, recognize text, or use mouse I-beam images. Multiple candidates, broad repaints and lost targets stop following. Status distinguishes selected-area fallback, searching, following an experimental pattern, ambiguity, loss and manual pause.

This cannot reliably distinguish a caret-shaped animation from a caret. Non-blinking carets may never acquire. Block/underline movement generally needs fresh blink evidence. Long bursts, horizontal field scrolling, large navigation jumps, reflow, clipped/fragmented shapes and targets outside the bounded search region can lose tracking. Detection may require several blink transitions after typing pauses. It is **not validated for continuous accurate following during fast typing**. Do not enable it by default on the strength of synthetic tests or the successful settled samples below.

## Evidence on December 1, 2026

The real-application oracle independently measured the bounding rectangle of blinking pixels across the entire otherwise idle display. It did not use the click position or feed coordinates to the production detector. Ambiguous/broad changes were marked unmeasurable. Only numeric results were retained. These assessments span prototype iterations; the address-bar case was repeated against the exact final verification APK. Other real-app rows describe the approach's demonstrated behavior during this pass, not a complete acceptance matrix for the final binary.

| Check | Demonstrated result |
|---|---|
| JavaScript / JVM / lint | 67 JavaScript and 30 JVM tests passed; release lint 0 errors, 24 warnings, 3 hints |
| Native moving-pixel acceptance | Fit, Fill height, Actual and custom; all four desktop edges; movement between rows; magnification without zoom-out; keyboard close/reopen; rotation; manual pause/resume; target loss and authenticated disconnect passed. Synthetic image coordinates belong only to the independent test renderer/oracle |
| Firefox ESR address bar, fixed 1920×1080 | Earlier iteration centered settled opening/short-text/navigation samples at 0 measured error. **Exact final APK:** opening centered at 0; short text, navigation, long text and resume all reported lost. This fails the requested moving-caret behavior |
| Mousepad multiline editor, fixed 1920×1080 | Fit and Fill runs centered settled opening, short-text, navigation and Enter positions with 0 measured X/Y error. Long text/field scrolling lost tracking |
| Xterm blinking block cursor | Acquired near the input row and centered settled opening/text/navigation samples with 0 measured error. A click farther from that row failed acquisition; later line/large movements lost tracking |
| Firefox native textarea, Actual size | Opening, short text and Enter samples centered at 0 measured error; navigation and wrapping intermittently lost tracking. Resume reacquired the wrapped caret |
| Firefox textarea, custom zoom + automatic sizing | Server resized to 1080×1428 above the IME. A sampled experimental tracking state was 17.3 CSS pixels off vertically; other movement lost tracking. Resume later reacquired at 0 measured error. This is a failure of the requested exact generic behavior, not a pass |
| Upgrade | Original-signer normal app upgraded in place from 1.0.5 (18) to 1.0.6 (19) on the managed emulator. Existing profile/encrypted password readable; all six preference-file hashes unchanged |
| Focused emulator regressions | CaretTyping, PhoneFeedback, TrackpadGesture, BackgroundSession, VncChallenge and InvalidPointer passed. Includes modifier tap/latch/cancellation, native file paths against a synthetic peer, pointer/scroll/pinch/right-click, 65-second background, activity/task recreation and one retained tunnel |
| Stock regressions | Manager TestStock passed real RDP and interactive VNC authentication, keyboard, bidirectional clipboard, saved login and disconnect-to-authenticated-Connections |

Real application samples were taken after short settling periods; they do not prove continuous tracking between those samples. Real multi-layer/translucent application caret cases, all real-app edge/mode combinations, arbitrary fonts/themes, production sessions and physical phone behavior remain unverified. The synthetic compositor test covers nesting/transforms and excludes the mouse sibling. A synthetic caret-shaped animation intentionally demonstrates the false-positive limitation.

`CaretTypingTest` exercises moving rendered pixels and native keyboard behavior. `CaretLabTest` / `Test-CaretLab.ps1` assess only the authorized disposable stock lab and retain numeric measurements, never screenshots. The latter checks the expected application has focus. The static click-fallback assertions in `PhoneFeedbackTest` were corrected to check centering; moving detection has its own acceptance test.

## Phone checklist

1. With experimental following off, click an address bar and open the keyboard from Fit/Fill/Actual/custom. Check readability, centering, edge padding and restoration on close.
2. Opt in only for a disposable field. Wait for a blinking pattern, type short text, then try long text, wrapping, Enter, Backspace, arrows and Home/End. Watch for loss or incorrect targeting; this candidate is not guaranteed to follow them.
3. Pan/pinch to pause; Show Keyboard to resume. Change fields, rotate, close/reopen the keyboard, and check for unwanted jumps or persistent borders.
4. Check pointer accuracy, two-thumb right-click/scroll/pinch, modifier combinations, clipboard, background/resume and disconnect-to-Connections. No phone installation or publication was performed by this pass.

The normal candidate is `Builds/GuacAndroid-1.0.6-19-release.apk`. The original 1.0.4 and 1.0.5 candidates remain available. Detailed sanitized measurements and final regression/stack status are in the private dated handoff.
