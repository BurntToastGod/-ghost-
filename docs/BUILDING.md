# Building Ghost

## Required toolchain

- JDK 17
- Android SDK Platform 35
- Android Gradle Plugin 8.5.0
- Gradle Wrapper 8.7

The wrapper distribution is `gradle-8.7-bin.zip`.

## Android Studio

1. Open the repository root.
2. Install Android SDK 35.
3. Select JDK 17 for Gradle.
4. Sync the project.
5. Choose the `app` run configuration.

## Command line

Linux and macOS:

```bash
./gradlew assembleDebug --no-daemon
```

Windows:

```bat
gradlew.bat assembleDebug --no-daemon
```

The debug APK is:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Other tasks

```bash
./gradlew testDebugUnitTest --no-daemon
./gradlew lintDebug --no-daemon
./gradlew assembleRelease --no-daemon
```

The release build currently disables minification and resource shrinking.
No release signing configuration is declared.
