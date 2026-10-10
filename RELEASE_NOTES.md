# GuacAndroid v1.0.1

- Fixed connection progress messages sometimes remaining after the remote session is ready.
- Added optional encrypted password storage and automatic Guacamole sign-in.
- Preserved existing server profiles and application settings during an in-place update.

Remember password is off by default. Invalid saved credentials pause automatic sign-in; network failures keep the saved password. Logout retains saved credentials without immediately signing in again. Use Forget password or uncheck the option to remove them. Existing Cloudflare and additional-authentication requirements still apply.

Install the signed APK over 1.0.0 without uninstalling. This is a draft for owner review; do not publish until phone acceptance and explicit approval. APK checksums and test results accompany the build. No new remote-control features, dependencies or server changes are included.
