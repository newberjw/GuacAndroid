# GuacAndroid 1.0.4

Local security candidate, version code 17.

- Remembered Cloudflare access now belongs to a single profile and server path. Users with ambiguous older grants may need one fresh browser sign-in.
- Saved Guacamole passwords survive a failed Keystore read. Automatic attempts pause until the credential can be updated.
- Server and gateway responses have a JSON nesting limit. Access authorization checks the destination on the outgoing request.
- The client uses OkHttp 4.12.1 with the maintainer's certificate blocklist.
- Outgoing clipboard text now reaches stock servers that acknowledge the stream after receiving its first data.

The update retains the existing package, profile format and password key aliases. Phone verification and a signing-policy decision remain pending.
