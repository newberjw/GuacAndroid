# Building

Use the included Gradle wrapper **9.6.0**, AGP **9.4.1**, Kotlin/Compose compiler **2.2.10**, JDK **25** (Java bytecode 17), Android SDK platform **37** (SDK manager package `platforms;android-37.0`), build tools **37.0.0** and platform-tools. Install the SDK separately and set `ANDROID_HOME` and `JAVA_HOME`, or use a local untracked `local.properties` for `sdk.dir`. Node **22 or later** runs the JavaScript tests; Python **3.11+** supports artifact verification. Dependencies are pinned; the resolved runtime inventory is under third_party. No absolute machine paths or private services are required.

On Windows use PowerShell 7 and `./gradlew.bat`; on Linux/macOS use `./gradlew` (the public Git entry is executable):

```
./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug assembleRelease lintRelease releaseDependencyInventory
node --test tests/*.test.cjs
```

AGP generates unit/instrumentation tests for the selected `testBuildType` only. For release unit tests run `./gradlew --no-daemon -PtestBuildType=release testReleaseUnitTest`. Release defaults to unsigned. For the dedicated test variant see below. PowerShell `./Build.ps1 Check` wraps normal checks; `Candidate` produces/checks an unsigned candidate under dist; `Verify` inspects an existing `-Apk`; `Clean` runs Gradle clean. These tools never publish or create keys.

All builds use local source, not a JavaScript CDN. Gradle downloads dependencies on the first build. This repository contains the wrapper JAR and pinned distribution checksum; a fresh checkout is sufficient given the documented SDK/JDK/network prerequisites. Byte-identical outputs across different JDK/SDK/OS versions are not guaranteed.

## Isolated emulator verification

Use an existing emulator, and always target its actual serial. Never globally restart shared ADB. The fixture is a bounded local synthetic protocol endpoint, not a Guacamole server and not a deployment dependency.

1. Run `python tests/prepare-verification.py` using Python with cryptography installed (tested version 50.0.2; version printed by that script). This generates only temporary verification TLS/signing material under ignored `.release-local/` and a test-only CA resource. Requires JDK keytool. Do not publish these files.
2. In PowerShell set `GUAC_CHECK_STORE` to the generated NOT-FOR-DISTRIBUTION.p12 path and `GUAC_CHECK_PASSWORD` from its private password file. Set `FIXTURE_TLS_KEY` and `FIXTURE_TLS_CERT` to the generated PEM files. Run `node tests/protocol-fixture.cjs --geometry`; it expires after 15 minutes.
3. Build `-PtestBuildType=releaseCheck assembleReleaseCheck assembleReleaseCheckAndroidTest testReleaseCheckUnitTest` with the wrapper.
4. Install both releaseCheck APKs with `adb -s SERIAL install -r PATH`. Grant the target app Android 17 local-network permission and Android 13+ notification permission through the normal prompts (or `pm grant` for automation).
5. Run `./Test-Emulator.ps1 -Serial emulator-NNNN` with the actual emulator serial. The helper installs only the isolated verification packages and runs each test class in a separate process with explicit targeting and timeouts; logs go to app/build/reports/emulator. Use `-SkipInstall` or `-Classes ReleaseReadinessTest` for targeted checks. It never starts/wipes an emulator or restarts ADB.

For manual per-class invocation use `adb -s SERIAL shell am instrument -w -e fixtureBase https://10.0.2.2:8786/ -e class dev.guacandroid.TrackpadGestureTest dev.guacandroid.releasecheck.test/androidx.test.runner.AndroidJUnitRunner`. Run classes separately: the app owns its account state for the process lifetime, and legacy tests/accessibility caches were not designed to share that state across classes.

The public release never trusts this CA. The debug variant separately permits HTTP only at the emulator host. For debug instrumentation the fixture can run without TLS and the endpoint argument can be omitted. `ReleaseReadinessTest` is specifically for releaseCheck; select the other classes for debug. New screenshots are written only from synthetic fixture states. Real-server and physical-phone checks are separate.

## Dependency and vulnerability review

Review new dependencies before upgrades. `releaseDependencyInventory` outputs exact runtime coordinates for license/advisory review. The December 2026 runtime review covers 64 coordinates; build/test advisories are assessed separately in the [security model](SECURITY-REVIEW.md). Test-only JSON-java is pinned to 20260719. No KAPT or shared/remote build cache is configured. This is a dated check, not a continuous monitor or guarantee. WebView/Android and server patches remain necessary.

The 1.0.2 BackgroundSessionTest distinguishes retained controller identity/tunnel opens from reconnect, checks continuing sync acknowledgements while hidden, and exercises the real notification actions. VncChallengeTest covers password-before-first-sync, streamed image readiness, rejection and a configured-password case. ProcessRecoveryTest runs with `maintenancePhase=arm`, an external `am force-stop` of only the verification package, then `maintenancePhase=verify`. UpgradePathTest is a historical 1.0.1-to-1.0.2 helper, not a generic command for the current candidate. Current upgrade validation must check the installed version/signer and use a read-only preservation probe before and after the identified higher-version update. Never downgrade/uninstall to force an upgrade test to pass. All these tests use synthetic credentials; none reads a real password.
