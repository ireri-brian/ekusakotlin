# Android versions and updates

Every GitHub Actions build records the workflow run number as the version code plus one and the commit SHA as the revision. Debug versions are named 0.1.RUN. Signed releases use the pushed v-prefixed tag as the version name. Settings shows the installed version, build and revision.

## One-time release setup

1. Create or reuse an Android release keystore. Keep a secure backup outside the repository. If creating one, run `keytool -genkeypair -v -keystore ekus-release.jks -alias ekus -keyalg RSA -keysize 2048 -validity 10000`.
2. In GitHub repository Settings > Secrets and variables > Actions, add repository secrets `EKUS_KEYSTORE_BASE64`, `EKUS_RELEASE_STORE_PASSWORD`, `EKUS_RELEASE_KEY_ALIAS` and `EKUS_RELEASE_KEY_PASSWORD`. The first is the base64-encoded keystore. In PowerShell, `[Convert]::ToBase64String([IO.File]::ReadAllBytes("C:\\path\\ekus-release.jks")) | Set-Clipboard` copies it for pasting into the secret field. Clear the clipboard afterward.
3. Keep the existing repository variables `SUPABASE_URL` and `SUPABASE_ANON_KEY`. The workflow needs permission to write repository releases.
4. Push a tag such as `v0.2.0` using `git tag v0.2.0` then `git push origin v0.2.0`. The workflow builds and publishes a signed APK on the GitHub release.

## Installing and updating

Install the signed release APK on the phone once. On launch the app checks the latest GitHub release, and Settings also offers a manual check. Download update opens the signed APK download in your browser. Open the downloaded APK to install. Android may ask you to allow installation from your browser or file manager.

Updates preserve app data when the package ID and signing key match. Previously installed debug APKs generally use a different key and may need to be uninstalled once before installing the signed release, which removes local app data. Keep using the same release keystore for future releases.

The updater uses the public GitHub releases API. Private repositories need a separately authenticated update service. Do not embed a GitHub token in the app. Debug artifacts remain available from Actions and are not signed with the release key.

