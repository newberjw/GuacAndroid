# Sign-in and layout candidate — 1.0.13 (26)

Private candidate for owner testing; not a published release. Built on 1.0.12, preserving its independent opening zoom, restore-on-close, full-off behavior, repeated Show Keyboard behavior and Trackpad letterbox coverage.

## Screens and recovery

Server profiles, browser authorization, the Guacamole account and remote-computer credentials now have separate explanations. Forms use a bounded width on larger windows and scroll with keyboard/system insets. Profile actions, connection headers and dialog actions wrap; session tabs remain the same five tabs and can scroll with the panel content in short windows.

Password fields have explicit Show/Hide controls and keyboard navigation. Saving is optional and described as enabling automatic Guacamole sign-in after access is ready. Ordinary server profiles do not show an irrelevant Cloudflare Forget action. Recognized local addresses receive local-network permission guidance where applicable. Login, cancellation and stale-result guards remain in the model.

Cloudflare recovery offers same-request reopening, another-browser selection, completion checking, cancellation, a fresh request and concise help. Transient transfer failure retains a usable request; invalid/mismatched responses fail closed. Attempts and time are bounded, duplicate collectors are rejected, and process loss requires fresh keys. Cancellation does not delete an existing stored grant. See [authentication and recovery](AUTHENTICATION.md) for supported and unsupported cases.

**How your data is handled** gives brief stage-specific wording and details: HTTPS to the configured server, optional local Keystore-backed password encryption, separate protected Cloudflare authorization, browser-owned identity-provider sign-in, and unsaved remote-computer credentials. Profiles/preferences are not claimed to be encrypted secrets. Hardware protection and other parties' behavior are not guaranteed. Screenshot protection, backup exclusions, normal TLS validation and credential scoping remain in place. See [Privacy](../PRIVACY.md).

## Experimental typing

Opening zoom and restore-on-close remain directly visible near the bottom of Display. Continuous pixel-based following is under **Advanced / Experimental**, with warnings about missed/incorrect targets and responsiveness. A newly installed/default preference is off. An existing explicit enabled preference remains enabled and the section initially opens to reveal that choice; no silent migration resets it.

The detector and renderer are unchanged. Synthetic regressions are not proof of reliable generic caret tracking. Nonblinking/styled/low-contrast carets, dense glyphs, scrolling fields, unrelated animation and lifecycle recovery still have demonstrated limitations. The full-off action disables opening assistance and pixel following; manual navigation and ordinary keyboard resizing continue.

## Validation scope

Validation results are recorded with the candidate handoff. Emulator window dimensions are measured in dp with actual font scale, rather than inferred from screenshot pixels. Size/font overrides are temporary and restored. Layout work follows Android's [adaptive-app guidance](https://developer.android.com/develop/adaptive-apps/guides/get-started-with-adaptive-apps): use the available window, accommodate resizing and alternate input, and test configuration changes.

Controlled Cloudflare tests exercise intercepted signed/encrypted provider responses. They do not establish real Cloudflare/IdP/MFA-policy compatibility. Stock connection tests use the isolated lab. No main-desktop connection or phone installation is part of this validation, and no physical tablet is claimed.

In the development environment, 34 JVM tests and 112 JavaScript tests passed; lint reported zero errors, 31 warnings and 3 hints. Native coverage includes authentication/storage, remote credential challenges, input, viewport, lifecycle, synthetic audio/caret behavior, and byte-verified 2 MiB Android document-picker download/upload. Stock lab RDP/VNC, saved-password reuse, application paste and bidirectional clipboard passed. Fixture file transfers are not represented as stock-server transfer validation.

Interactive layout coverage used measured windows of 320 x 640, 412 x 915, 800 x 360, 600 x 960, 900 x 1280 and 1280 x 800 dp, with normal, 1.3 and 2.0 font scaling as applicable (12 configurations). An actual approximately 315 x 400 dp split task was also exercised. Failed initial automation attempts were retained and affected cases rerun after correcting scroll discovery and waiting for newly attached dialog windows. Explicit password-keyboard tests passed at small-phone, short-landscape and small-tablet sizes with positive measured keyboard insets. A floating handwriting input surface is not counted as an occluding soft keyboard. All temporary emulator overrides are restored.

The final candidate is `GuacAndroid-1.0.13-26-release.apk`, package `dev.guacandroid`, minimum Android API 26, target API 37, non-debuggable and signed with the existing certificate. SHA-256: `3F0850C088C42C4E21F8E18F1105E59CBFA79E405416581FD14D4FDB9E2F0592`. The focused APK check found no verifier classes/private test assets and confirmed the unchanged renderer/typing assets match source; it is not the final publication privacy/history audit.

An actual original-signer emulator upgrade from 1.0.12 passed without uninstalling or clearing data. Existing profile/preference file bytes were identical and saved encrypted credentials remained readable before and after. No phone installation was performed.

## Phone acceptance checklist

1. Install this signed APK over the existing app. Confirm profiles, remembered passwords and display/typing preferences remain.
2. Open/edit a server profile. Check labels, scrolling, password visibility, keyboard Next/Done, Cancel/Back and the data-handling explanation at your preferred text size.
3. Try plain Guacamole sign-in, saved-password sign-in, explicit logout, offline/retry and Forget. Confirm these actions remain distinct from disconnect and browser authorization.
4. On your Cloudflare profile, approve in the browser, return manually, and check completion. Try reopening the same request, selecting another browser, cancellation and a fresh request. Never paste cookies/tokens into the app or chat.
5. Open a connection that requires additional computer credentials. Confirm the prompt identifies the remote-computer stage and clears after successful input.
6. Rotate and, where available, resize/split the app. Check every control tab, resolution dialog, clipboard/files, About and confirmations with normal and large text. Close/Cancel and primary actions must remain reachable.
7. Test pointer movement/clicks, scroll/pinch, keyboard/modifiers, audio, both clipboard directions, a small allowed file transfer and background/resume. Disconnect should return to authenticated Connections.
8. Verify Display opening/restore/full-off controls, repeated Show Keyboard and letterbox input. Check the experimental section shows your saved choice; leave following off if it interferes.

The next publication gate is owner phone testing, followed by the exact-final source/history/APK audit and outstanding privacy/licensing decisions. See the [approval and release-asset plan](RELEASE-CANDIDATE-PROCESS.md). Rebuilding after approval requires identifying the new bytes and repeating affected validation.
