# Psst release workflow

Publish every successful Psst build produced for delivery as a signed release on the Android downloads page at https://tomerhome.org/utils/android/#psst. Treat publication as part of the build task. There is no separate test build.

- Advance `versionName` and `versionCode` in `app/build.gradle.kts`.
- Run `./gradlew testDebugUnitTest lintDebug assembleRelease`.
- Sign `app/build/outputs/apk/release/app-release-unsigned.apk` with the Psst release key (`org.psst`, certificate SHA-256 `AA:31:08:47:AF:7E:33:9B:08:4B:AF:90:52:52:8E:C7:71:45:7E:94:F3:2C:60:9B:B3:6F:8D:DF:5D:76:0A:C2`): `zipalign -p 4`, then `apksigner sign`, then `apksigner verify --print-certs`. The keystore and its password live outside the repository; never commit or print them. Publish it as `psst-<version>.apk`.
- Update the Psst card: heading version, a "New in <version>" note ahead of the earlier notes, the APK link, and the SHA-256 checksum. Preserve the other app listings, and back up the live page as `index.html.bak-psst-<version>` before replacing it.
- Verify the APK's checksum and the page over HTTPS before removing the previous APK.
