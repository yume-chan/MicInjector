# Android virtual microphone demo

Inject PC speaker output into Android microphone input, like connecting an audio cable from PC output to Android microphone input.

## Requirements

* Android 13 or newer: Has the API and permission to create virtual microphone devices and route them to apps
  * USB debugging enabled
* Windows: The client side uses [cpal](https://github.com/RustAudio/cpal) to capture system output, which supports Windows (and macOS, not tested, but not Linux [RustAudio/cpal#906](https://github.com/RustAudio/cpal/issues/906))
  * ADB installed and running
  * Android SDK (or Android Studio) installed
  * Node.js installed

## Limitations

* Only work with some app: Android has multiple capture "presets". This example uses [CAMCORDER](https://developer.android.com/reference/android/media/MediaRecorder.AudioSource#CAMCORDER), which should work with Camera app. It's possible to inject into multiple presets at the same time, but just not implemented in this demo.
* Latency: Each step of capturing, transmission, and injection adds latency. By recording the PC screen and injected audio using Camera app at the same time, the total latency is around 100ms.
* Doesn't support switching output device on PC: The client must be restarted when default output device changes ([RustAudio/cpal#754](https://github.com/RustAudio/cpal/pull/754))

## Build and run

### Build server

```sh
.\gradlew.bat assembleDebug
```

### Install client dependencies

```sh
pnpm i
```

### Run client

```sh
node src/index.js
```
