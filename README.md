# swe-android-cli (SwissEph CLI)
https://play.google.com/store/apps/details?id=swisseph.cli

swe-android-cli allows to test Android SE library using reference test utility:
- https://github.com/aloistr/swisseph/blob/master/swetest.c

## Building

You need a JDK 17 or newer to start Gradle and the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `local.properties`) with its
licenses accepted. Gradle downloads the rest: itself, the libraries, the SDK platform, and a JDK 21 for its daemon if there is none.

```
./gradlew :app:assembleDebug          # the APK is build/app/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # the tests that need no device
```

On Windows it is `gradlew.bat`. The native library is in the repository, already built (`app/src/main/jniLibs`). To build it from
`jni/` run `ndk-build` of the Android NDK in the root folder (`build.cmd` on Windows) and copy `libs/*` to `app/src/main/jniLibs`.

## License

This project is licensed under the GNU Affero General Public License v3.0 or later (SPDX: AGPL-3.0-or-later): see [LICENSE](LICENSE) and [NOTICE](NOTICE).

It uses the [Swiss Ephemeris](https://github.com/aloistr/swisseph) (Copyright (C) Astrodienst AG, Switzerland),
which is dual-licensed: GNU AGPL or Swiss Ephemeris Professional License. This project uses it under the AGPL.
Software that includes this project must be distributed under the AGPL with its complete source code
(for network services too, AGPL section 13), unless the Swiss Ephemeris Professional License applies:
see https://www.astro.com/swisseph/swephinfo_e.htm.
