# GuacAndroid release notes

## 1.0.14 / code 27

See [current changes](CHANGELOG.md#1014--owner-accepted-candidate), [exact artifact, owner acceptance and verification](docs/RELEASE-VERIFICATION-1.0.14.md), and [release v1.0.14](https://github.com/newberjw/GuacAndroid/releases/tag/v1.0.14). The owner accepted the existing APK after phone verification. Apache-2.0 licensing and public promotion are approved; the owner accepted the known retained historical author-email exposure while provider cleanup remains requested. No rebuild or tag movement accompanies documentation updates.

## Historical 1.0.4

Local security candidate, version code 17.

- Remembered Cloudflare access now belongs to a single profile and server path. Users with ambiguous older grants may need one fresh browser sign-in.
- Saved Guacamole passwords survive a failed Keystore read. Automatic attempts pause until the credential can be updated.
- Server and gateway responses have a JSON nesting limit. Access authorization checks the destination on the outgoing request.
- The client uses OkHttp 4.12.1 with the maintainer's certificate blocklist.
- Outgoing clipboard text now reaches stock servers that acknowledge the stream after receiving its first data.

The update retains the existing package, profile format and password key aliases. Phone verification and a signing-policy decision remain pending.
