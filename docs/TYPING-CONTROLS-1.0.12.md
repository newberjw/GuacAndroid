# Typing view controls — 1.0.12 (25)

This revision preserves the five control tabs. The bottom of **Display** now contains
three saved, independent preferences:

- **Zoom on keyboard open**: readable local magnification. With following off,
  opening centers the last remote click; that point is not proof of a text field or
  insertion caret. With following on, opening magnifies the current viewing center
  while detection searches. Only a confirmed pixel target may recenter elsewhere.
- **Experimental caret following**: local, transient pixel analysis. Off by default;
  an explicit choice is now remembered. Following can be enabled without opening
  zoom, in which case it preserves the chosen scale.
- **Restore view on keyboard close**: restores the saved view only when there was
  no deliberate manual adjustment. Turning it off keeps the current scale and view
  intent, subject to the changed viewport and normal desktop bounds.

**Turn off typing assistance** disables both opening assistance and following.
Keyboard resizing and manual navigation continue; typing cannot start pixel reads,
zoom or recentering. The restore preference remains saved for later assisted use;
it has no effect while assistance is fully disabled.

## Corrections

Show Keyboard previously re-armed opening assistance even with the IME already
visible. That could center an old click/search point after a manual pan or zoom.
It now preserves the view and resumes following only through fresh evidence.
Changing a preference or clicking another field also does not replay opening
centering. A retained search location is never used as a confirmed viewport target.
Keyboard hiding cancels analysis immediately; view restoration waits for settled
insets. A rapid hide/show preserves the viewing session instead of replaying an
opening jump. A new opening does not inherit an old keyboard-visible flag.

Trackpad input now covers the union of the viewport and remote image. Previously,
a negative image origin combined with typing's temporary edge allowance could
leave a right/bottom letterbox region outside the input plane. Direct touch remains
image-only and Pan remains viewport-wide. Gesture classification is unchanged.

Debug builds can expose a bounded list of automatic movement reasons and geometry
through `typingDiagnostics()`. Release builds leave this disabled. No screen pixels,
clipboard contents, typed text or credentials are included.

## Remaining limits

The detector is unchanged in this revision. Stock Guacamole does not supply remote
text-focus/caret metadata. Local mouse-cursor layers are excluded from capture, but
a pointer painted into a remote or nested desktop is ordinary image content.
Static or ambiguous glyphs, low contrast, nonstandard carets and unrelated animation
can still prevent acquisition or cause a false target. Searching/lost is not success.
No blanket mouse exclusion, OCR service, companion or server change was added.
Real Firefox tests still include slow acquisition, missed nonblinking carets and
loss after editing/lifecycle changes. Turning assistance off removes pixel reads;
this revision does not claim another tracking-performance improvement.

Typing's temporary edge allowance can center a confirmed in-desktop target near an
edge. Manual navigation, fully disabling assistance, and keyboard closure restore
normal bounds; exact centering may then be impossible. Local zoom never changes the
remote resolution or opens another tunnel. Optional automatic sizing is unchanged.

## Phone verification

1. In Display, turn assistance off; open the keyboard, type, pan and pinch.
   Confirm there is no typing-driven zoom or return to an old position.
2. Enable opening zoom only. Try restore on/off and close/reopen the keyboard.
   Remember that this mode uses the last click, not detected remote focus.
3. With the keyboard already open, pan/zoom and tap Show Keyboard again.
   It should not jump to a blank area or change your chosen zoom.
4. Enable experimental following in a disposable light editor and dark field.
   Try a nonblinking caret, dense gray text, wrapping, deletion, another field,
   and resumed typing after pan. Note missed or wrong targets separately from lag.
5. Start trackpad gestures in each letterbox margin, cross onto the image, and test
   scroll, two-thumb right-click and pinch with the keyboard open and closed.

Emulator measurements cannot establish physical-phone responsiveness or generic
caret-tracking reliability. Detailed current validation belongs in the private report.

## Validation scope

112 JavaScript tests, 30 JVM tests, release lint (zero errors), isolated native
controls/input/lifecycle/storage/transfer regressions and stock RDP/VNC checks ran
on the restored VM. The new controls test exercises real IME transitions, persisted
preferences, repeated Show Keyboard, restore choices, letterbox touch and rotation.
Independent real-caret reference runs remain separate from observer-free timing.
Linux lab success does not establish the recording's Windows/Notepad++ behavior.
