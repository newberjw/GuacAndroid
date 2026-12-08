# Typing view and experimental following

Display keeps three independent settings within the existing five-tab controls:

- Opening zoom magnifies the selected typing area when the keyboard opens. It is an anchor-based viewing aid, not proof of insertion-caret detection.
- Restore on close optionally returns to the saved view while respecting deliberate adjustments.
- Advanced / Experimental contains continuous pixel-based following. It may miss the caret, select an incorrect target, lose a field during scrolling/wrapping, or stall during readback. Disable it when it interferes.

Following defaults off. An explicitly saved enabled preference is retained and the Experimental section opens to expose it. Full-off disables typing-driven opening zoom, centering and pixel analysis; ordinary viewport resizing and manual navigation remain available.

Repeated Show Keyboard while already visible preserves the view. Pointer movement, scrolling, pan and pinch take priority. Resumed typing must revalidate evidence before following. The last click, mouse I-beam and character count are not insertion-caret coordinates. Exact centering can be limited by panning bounds near desktop edges.

Analysis stays local and transient; no screen images, typed text or reference coordinates are uploaded or stored by the detector. Stock Guacamole supplies no generic text-field/caret metadata. Synthetic or isolated-browser success is not reliable generic tracking, and emulator timing is not proof of physical-phone responsiveness. Historical candidate notes retain measured failures.
