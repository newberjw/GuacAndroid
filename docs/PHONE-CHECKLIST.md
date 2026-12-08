# Phone acceptance — current candidate

Use the normal signed 1.0.14 / code 27 APK identified by its release checksum. Install as an update; do not uninstall or clear data. Phone acceptance has not been inferred from emulator results or permission to publish a private prerelease.

1. Confirm existing profiles, encrypted saved-password access and display/typing preferences survived. Leave experimental following off unless deliberately evaluating it.
2. Check plain/saved Guacamole sign-in, rejected-password/offline recovery, Forget and explicit logout. Use only an authorized disposable remote connection. Remote-computer prompts are separate from the Guacamole account.
3. If applicable, test real Cloudflare approval, manual return/Check, same-request Reopen/alternate browser, cancellation and fresh request. Never send passwords, codes or authorization URLs in an issue.
4. In portrait/landscape and normal/enlarged fonts, reach all form actions, Close/Cancel and the five panels with the keyboard visible. Emulator tablet layouts are not physical-tablet acceptance.
5. Check pointer/click/scroll/pinch, modifier tap/latch/release, typing full-off/opening/restore settings, explicit clipboard actions, offered file transfers and a known audio source. Report server restrictions separately from client failures.
6. Home/return should preserve the existing session where Android/network policy permits. Use notification Return/Disconnect, then reconnect explicitly. Disconnect returns to authenticated Connections; logout is separate.
7. Review sanitized sign-in/Session diagnostics if a problem occurs. Include version, steps and observed status, without private desktop images, endpoints, tokens or passwords.

See [troubleshooting](TROUBLESHOOTING.md), [experimental limitations](EXPERIMENTAL.md) and [publication gates](RELEASE-CANDIDATE-PROCESS.md). Any rebuilt APK is a newly identified candidate requiring affected checks.
