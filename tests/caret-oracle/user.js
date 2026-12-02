// Disposable Firefox profile only. The app does not read these settings.
user_pref("toolkit.legacyUserProfileCustomizations.stylesheets", true);
user_pref("browser.startup.homepage_override.mstone", "ignore");
user_pref("browser.shell.checkDefaultBrowser", false);
// Preserve ordinary rendering/focus preferences during independent test queries.
user_pref("remote.prefs.recommended", false);
