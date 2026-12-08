# Signing in and recovering access

GuacAndroid uses the existing Guacamole server. It has no separate app account.

1. **Server profile:** a label and full HTTPS Guacamole address, including its deployment path. A remembered username belongs to Guacamole sign-in. Renaming a profile keeps its credentials; changing its address invalidates credentials scoped to the old address.
2. **Browser sign-in, when required:** the supported Cloudflare Access flow authorizes this app to reach that server. The browser handles identity-provider credentials and approval. This does not itself sign in to Guacamole.
3. **Guacamole account:** username/password authentication retrieves the existing connections the server permits. Optional encrypted password saving enables automatic sign-in after server access is ready. Rejection or an additional challenge pauses automatic use; a network error does not delete the saved password.
4. **Remote computer:** a connection may separately request RDP/VNC credentials. These are used for that connection and are not saved by GuacAndroid.

## Browser recovery

**Reopen browser request** and **Choose another browser** reuse the current encrypted handoff request. Finish approval, then return to GuacAndroid manually if necessary. **Check browser sign-in** checks for a verified application grant; a successful browser page is not proof the app received one. Only one collector runs at a time.

A temporary network failure permits another check of the same request. A request lasts at most five minutes with ten transfer attempts shared across checks. **Cancel browser sign-in** invalidates that attempt, retaining existing saved credentials. **Start a new request** creates fresh cryptographic keys and makes the old browser request obsolete. If Android ends the process, the in-memory transfer key is lost; the app explains that a fresh request is needed.

If no browser opens, install/enable an ordinary HTTPS browser or choose another installed one. Certificate errors, invalid responses, mismatched application tokens and expired grants are not accepted. Check the configured address, connection and administrator's access policy. Local-network permission guidance is shown for recognized local addresses on Android versions that require it; public HTTPS servers do not need that permission. A private hostname may also resolve to a LAN address even when the client cannot recognize it from its name.

**Copy sign-in diagnostics** includes only versions, authentication-state flags/counts and allowlisted failure categories. It excludes addresses, identities, request URLs, passwords, tokens and provider responses. Review reports before sharing.

Cloudflare documents browser approval, an encrypted transfer, and its own CLI token retrieval in the [official CLI tutorial](https://developers.cloudflare.com/cloudflare-one/tutorials/cli/). This implementation follows the application-scoped transfer in [cloudflared 2026.9.3 token.go](https://github.com/cloudflare/cloudflared/blob/2026.9.3/token/token.go) and [transfer.go](https://github.com/cloudflare/cloudflared/blob/2026.9.3/token/transfer.go). The CLI token command is not a universal recovery flow for Android. This app does not add a manual cookie/token field, extract browser secrets, or request administrator service credentials.

Only the implemented Cloudflare Access handoff is supported. Guacamole SAML/OIDC/MFA submission, arbitrary gateway providers, custom/FedRAMP Cloudflare domains and policies requiring an unsupported client/device-compliance mechanism remain unsupported. The app cannot bypass MFA or access policies. Ask the server administrator whether the supported native flow is allowed; no server reconfiguration is required for ordinary stock username/password Guacamole.

## Disconnect, logout and Forget

- **Disconnect:** closes the remote desktop and returns to authenticated Connections.
- **Log out:** clears the local Guacamole account and its Cloudflare grant and attempts server-token revocation. Saved Guacamole passwords remain; automatic sign-in does not immediately restart. Browser SSO is separate.
- **Forget password:** removes the locally saved Guacamole password for the selected scope.
- **Forget Cloudflare sign-in:** removes the locally stored application authorization, without deleting browser cookies or another profile's authorization.

The concise **How your data is handled** explanation appears on relevant screens. [Privacy and data handling](../PRIVACY.md) describes encryption, memory, screenshots, backup exclusions and third-party boundaries. Profiles and preferences are not all encrypted; hardware-backed Keystore protection is device-dependent.
