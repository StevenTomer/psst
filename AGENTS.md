# Psst release workflow

Publish every successful Psst build produced for delivery as a versioned test APK on the Android downloads page at https://tomerhome.org/utils/android/. Treat publication as part of the build task.

- Advance `versionName` and `versionCode` in `app/build.gradle.kts` for a new test release.
- Run `./gradlew testDebugUnitTest lintDebug assembleDebug` and publish the checked `org.psst.test` debug APK.
- Update the Psst section on the downloads page with the version, release notes, APK link, and SHA-256 checksum. Preserve the other app listings and back up the live page before replacing it.
- Verify the APK and page over HTTPS before removing the previous test APK.
