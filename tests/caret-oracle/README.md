# Independent real-caret assessment

These files belong only to a disposable Firefox profile in the authorized lab. `user.js` enables the included `chrome/userChrome.css`, which colors the native address-bar caret magenta. `fields.html` supplies ordinary native textarea/input controls with the same test color, different font sizes and a dark second field. No JavaScript simulates caret motion.

`Test-CaretLab.ps1 -Continuous` enables a test-only WebView oracle during individual native IME commits. It samples composed display pixels in memory, identifies a unique magenta vertical bar, and records only counts and center-error aggregates. The production detector receives no oracle parameters or results. Missing/ambiguous samples are unavailable, not successes. After entry, a separate temporal oracle measures settled blinking pixels.

The assessment deliberately reports failed tracking rather than making its runner's completion equivalent to feature acceptance. See `docs/TYPING-NAVIGATION-1.0.7.md`. The oracle and altered caret color impose test limitations; retain ordinary-theme and physical-phone verification separately. Never use these profile changes or fixtures on production services, and never save captured pixels or typed text in reports.
