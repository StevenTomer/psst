# Psst release workflow

The Psst card on the Android downloads page (https://tomerhome.org/utils/android/#psst) has two downloads:

- **Signed release** (main download): `psst-<version>.apk`, package `org.psst`, signed with the Psst release key. The current release is 0.2.0. Its signing key is not kept in this repository or on the build machine. Never replace or remove the signed release, or change its card text, version, certificate, or checksum, unless the user provides a newly signed release APK.
- **Test build** (secondary): `psst-<version>-test.apk`, package `org.psst.test`, the debug APK. It installs separately from the release app and has its own alarms.

Publish every successful Psst build produced for delivery as a versioned test build on that card. Treat publication as part of the build task.

- Advance `versionName` and `versionCode` in `app/build.gradle.kts` for a new test release. Keep `versionCode` above the signed release's.
- Run `./gradlew testDebugUnitTest lintDebug assembleDebug` and publish the checked `org.psst.test` debug APK as `psst-<version>-test.apk`.
- In the Psst card, set the heading to `Psst <release version> · test build <test version>` and update only the test-build paragraphs below the release checksum: "Test build <version>" with release notes and the APK link, the debug signing certificate (SHA-256), and the test build's SHA-256 checksum. Preserve the signed release entry and the other app listings, and back up the live page as `index.html.bak-psst-<version>` before replacing it.
- Verify the test APK's checksum and the page over HTTPS before removing the previous test APK.
