# Troubleshooting

## Authentication

Identify the stage using the [sign-in guide](AUTHENTICATION.md): server address, browser/gateway approval, Guacamole account, or remote-computer credentials. These passwords/authorizations are not interchangeable.

- Browser approved but still waiting: return manually and Check browser sign-in. Reopen/Choose another browser reuses the attempt; Cancel and Start a new request invalidates it. Process loss requires a new request.
- Expired/rejected gateway grant: retry the supported flow. Never extract browser cookies/tokens or disable certificate validation. Unsupported device/MFA policies cannot be bypassed.
- Account rejected or additional challenge: update credentials. Saved-password automation pauses on rejection; unsupported Guacamole SSO/MFA submission is not fixed by retrying indefinitely.
- Saved password unavailable: enter it again. Failed decryption preserves ciphertext and pauses automation. Forget explicitly removes it. No plaintext export/recovery feature exists.
- Cannot reach server: verify its full HTTPS deployment path, network and certificate. Native requests refuse redirects. Use the final address supplied by the administrator. Local-network permission applies to LAN destinations, including private DNS, not every public HTTPS server.

## Desktop, clipboard and files

- Tunnel failure: verify WebSocket proxying and server permissions. There is no HTTP fallback. Reconnect may create a new remote session; background survival is not guaranteed through process death/network changes/timeouts.
- Paste has no effect: focus the intended application yourself, release held keys and choose its supported shortcut. Acknowledgement is not proof of insertion. No synthetic click or Enter is sent.
- Copy has no text: the remote must send clipboard text first. The client cannot fetch arbitrary unsent clipboard contents.
- Files unavailable: the connection must advertise stock streams/filesystems. Android pickers select source/destination. Providers may refuse partial-download cleanup; partial remote uploads may remain. Acknowledgement is not a durability guarantee.
- No audio: Session distinguishes no offered stream, unsupported format, missing data, suspended playback and mute/background state. Use a known sound source; an idle desktop proves nothing. Microphone forwarding is not implemented.
- Typing view jumps/lags: disable continuous following in Display → Advanced / Experimental. Opening zoom and restore-on-close remain separate; full-off retains manual navigation. See [typing settings](EXPERIMENTAL.md).

## Safe diagnostics

Copy sign-in diagnostics for authentication state or Session diagnostics for renderer/input/transport state. These contain bounded metadata rather than credentials, endpoint names, clipboard contents or keystrokes. Review before sharing. Never attach private desktop screenshots, authorization URLs, raw network captures, passwords or tokens. Credential-screen protection stays enabled. Follow [SECURITY.md](../SECURITY.md) for suspected vulnerabilities.
