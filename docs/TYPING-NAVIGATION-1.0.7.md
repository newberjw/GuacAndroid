# 1.0.7 keyboard-navigation candidate

**Continuous moving-caret following remains unfinished.** This candidate preserves 1.0.6's keyboard-opening zoom and repairs navigation while the Android keyboard is open. The local pixel detector remains experimental, session-only and **off by default**. A centered click is not evidence of a tracked insertion caret.

## Established causes and changes

The 1.0.6 session code disabled trackpad edge-follow whenever a typing session existed, including paused sessions. Remote mouse coordinates could change while the pointer moved outside the visible area. Simply removing that condition would have fought the default typing aid, which recentered its old click every sampling tick.

1.0.7 gives deliberate pointer movement, scrolling, pan and zoom control of the view. Trackpad edge-follow keeps the pointer reachable regardless of detector availability. Automatic centering pauses during a gesture and does not snap back to the previous click afterward. The selected-area fallback centers once after opening or a new click, rather than continuously. A new remote click replaces the typing search target. With experimental detection enabled, subsequent typing permits a fresh search; it supplies no position and cannot recenter a stale click. Show Keyboard remains an explicit way to resume from the current viewing area after manual navigation.

The WebView continues receiving gestures while the native Android input connection retains keyboard focus. Closing the keyboard restores ordinary WebView focus behavior. Local zoom remains separate from remote resolution, with the existing automatic-resize debounce unchanged. Temporary typing edge allowance and view restoration remain: deliberate adjustments are respected on close.

Stock Guacamole has mouse-cursor and rendered-display information, not a generic insertion-caret rectangle. The official bundled client is unchanged. The experimental detector still operates only on bounded, ephemeral composed display pixels, excludes the separate mouse layer, and exports no screenshots or typed text.

A focused failing regression demonstrated that adjacent new glyph ink could fragment the detector's full-height caret candidate: its old rule required clear contrast on both sides of every row. The experiment now uses a previously acquired bar's ink and height with contrast on either side, retains that numeric model briefly after loss, and searches around the last confirmed target rather than returning to the old click. This improves the synthetic case; it **does not establish reliable real-app continuity**. Broad repainting, hidden/non-blinking carets, field scrolling, ambiguous shapes and search-region limits remain problems. A caret-shaped animation is inherently ambiguous under this approach. Do not enable the detector by default.

## Evidence and limits

The December 1 18:53 phone recording was reviewed across its full duration, with both existing local audio transcripts. Its magnification improvement and missing sustained following are consistent with the implementation. Video, audio and transcripts remain private and outside this repository.

The untouched 1.0.6 verification APK was first tested in disposable Firefox at fixed 1920×1080 / Fill height. It acquired the opening caret at zero measured center error, then lost it after text/navigation. A new JavaScript regression also failed on the original keyboard-open edge-follow restriction before the repair.

For continuous measurements, a disposable Firefox profile colors the **real native caret** magenta solely for an independent pixel oracle. Production detection receives no color hint, coordinates, fixture state or character-count estimate. Native IME commits are sent individually about 110 ms apart, while an independent in-memory sampler measures the rendered caret about every 100 ms. Missing/ambiguous samples are explicitly unmeasurable. These test-theme results do not prove behavior across ordinary themes. Separate full-display blink measurements assess settled positions. Neither oracle stores frames or text.

| Final verification-app assessment | Actual result |
|---|---|
| Firefox address bar, fixed 1920×1080, Fill selected before click/keyboard | Magnified to 3.706 physical pixels per remote pixel. Continuous run: 35 measurable samples out of 200; **0 centered within 2 CSS pixels**, 25 offscreen; maximum measured center error 912 CSS pixels. 165 samples unmeasurable. Tracking failed. |
| Firefox native multiline textarea, fixed 1920×1080, Actual size | Opening, settled short text, arrows/Home/End/Backspace and Enter centered at zero measured error. Continuous wrapping run: 37 measurable samples out of 201; **0 centered**, 27 offscreen; maximum error 567 CSS pixels. 164 samples unmeasurable. Long text lost tracking. |
| Keyboard-open navigation in both real Firefox cases | Eight touchscreen swipes moved the remote pointer; its cursor image was drawn and reachable above the IME. Tracking paused. Keyboard focus remained, subsequent remote clicks and text reached the field. |
| Second field, dark background / larger font | Clicked from the textarea into a real horizontally scrolling input. A settled 29-pixel-high caret centered at zero error. Typing after manual pan lost tracking; explicit Show Keyboard later reacquired at zero error. This is recovery after settling, not continuous success. |
| Custom zoom with automatic sizing | Remote size settled at 1080×1428 above the IME. Opening and some later settled samples centered; short text and Enter lost tracking, and one navigation sample reported tracking while 4 CSS pixels off center. Keyboard-open pointer navigation passed. This is not exact caret-following acceptance. |
| Native Mousepad editor, fixed 1920×1080 / Fill | Assessment attempted twice. It lost tracking, and broad simultaneous changes invalidated many independent blink measurements. No reliable editor-tracking result is claimed. |

Continuous tracking is a failed acceptance requirement, even where the test runner successfully completed an assessment. The sampled zero-error positions after typing stopped cannot be substituted for continuous following. Real application coverage is bounded; arbitrary fonts/themes, all edge/mode combinations, production connections and physical thumb feel are not established by these tests.

The existing manager's offline checks passed: **30 JVM tests, 69 JavaScript tests, release lint 0 errors / 24 warnings / 3 hints**. The unchanged official client and coordinated gesture path remain in use. Synthetic moving-caret coverage remains explicitly separate from the failed real-application continuous requirement.

Seven native regression classes passed: KeyboardNavigation, CaretTyping, PhoneFeedback, TrackpadGesture, BackgroundSession, VncChallenge and InvalidPointer. Coverage includes keyboard-open pointer edges/clicks/pan/pinch, unavailable detection, native IME focus, close/reopen/rotation, synthetic caret movement across all four viewing modes/desktop edges, modifier safety, scroll/right-click/pointer mapping, 65-second background persistence and task/activity recreation. The stock lab regression passed real RDP and interactive VNC authentication, input, bidirectional clipboard, saved login and disconnect-to-authenticated-Connections.

The managed emulator upgraded **in place from 1.0.6 (19) to 1.0.7 (20)** with the original signer. Its existing profile and encrypted password remained readable; all six preference-file hashes were unchanged. The installed APK checksum was verified. No normal app data was cleared or uninstalled.

## Candidate and phone checklist

Normal update: `Builds/GuacAndroid-1.0.7-20-release.apk`, package `dev.guacandroid`, version 1.0.7 / code 20. Original certificate SHA-256 remains `C527D0EAFE4272C0E9C90903A49A8B179A83BE718CD0262F3357343A2187062F`. Existing APKs and the signing-policy decision are preserved. No phone installation, push or publication is authorized or performed by this pass.

APK SHA-256: `6F8B6B46BA1CA493FE1CB824836CC083534488A65FA12A13421BE1F922E541A4`.

1. Leave experimental following off. At fixed 1920×1080 / Fill height, click Firefox's address bar and open the keyboard. Check the preserved readable zoom.
2. Keep the keyboard open. Move the trackpad pointer across the desktop, click another field, scroll, pan and pinch. Check pointer visibility, accurate clicks, retained keyboard and no snap back to the previous field.
3. Type, close/reopen the keyboard and rotate. Manual view adjustments should be respected. **Continuous caret centering is not fixed by this candidate.**
4. If assessing the optional experiment, watch its searching/lost/paused status and stop using it if it follows the wrong pattern. Check modifier combinations, two-thumb right-click, clipboard, background/resume and disconnect-to-Connections.

The managed emulator and five private lab containers were gracefully stopped, with the detached keepalive released and snapshot directories preserved. Sanitized final regression results, upgrade evidence and stack shutdown are recorded in the private dated handoff. The earlier [1.0.6 report](TYPING-FOCUS-1.0.6.md) remains historical evidence.
