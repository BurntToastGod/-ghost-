# Flashlight

A small, privacy-friendly Android flashlight that controls the phone's built-in camera flash. On supported devices running Android 13 (API 33) or newer, brightness can be adjusted while the light is on. Older or unsupported devices still get reliable on/off control.

## Features

- One-tap camera-flash control with live on/off status.
- Adjustable torch strength on compatible Android 13+ devices.
- Camera permission requested only when the user turns the light on.
- Flash availability and unsupported brightness controls are explained in the app.
- The light is switched off when the app leaves the foreground.
- No camera preview, network access, analytics, or third-party app dependencies.

## Build

Open this directory in the latest stable Android Studio, or build from a machine with JDK 17 and Android SDK Platform 35 installed:

```sh
./gradlew assembleDebug
```

Install the debug APK on a device with a camera flash:

```sh
./gradlew installDebug
```

The generated APK is at `app/build/outputs/apk/debug/app-debug.apk`.

## Brightness support

Torch strength adjustment is provided by Android's Camera2 torch-strength API (API 33+). The device must report more than one supported torch-strength level. Other devices expose the slider as unavailable rather than pretending dimming is supported.

## Permissions

The app requests only `android.permission.CAMERA`, which Android requires for camera-flash access. It does not take pictures or record video.
