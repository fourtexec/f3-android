# F3 OTG

A fully native Android app for checking USB OTG flash drives for fake capacity,
cache aliasing, and wrapped addresses.

F3 OTG is a Kotlin/Jetpack Compose port of the probing idea from
[F3](https://github.com/AltraMayor/f3). It does not bundle the F3 C binaries and
does not use JNI. The app talks to mass-storage devices directly through
Android's USB Host API and the SCSI bulk-only transport (BOT).

> **Destructive test.** A probe overwrites the area after the first 1 MiB of the
> drive. Use a disposable drive. Never probe the only copy of your data.

## Features

- Native USB mass-storage access: CBW/CSW, `INQUIRY`, `TEST UNIT READY`,
  `READ CAPACITY(10/16)`, `READ(10/16)`, `WRITE(10/16)`,
  `SYNCHRONIZE CACHE(10)`, and `REQUEST SENSE`.
- F3-style salted block patterns with a 7-bit error tolerance.
- Phased progress instead of a linear 0–100% bar:
  1. cache-size search,
  2. address-wrap search,
  3. sampling of the real capacity.
- Batched writes and exactly one `SYNCHRONIZE CACHE` per write phase before
  reads. No cache flush after every sector.
- Bulk-transfer timeouts from 5 to 15 seconds so fake sectors can stall without
  killing the probe.
- Foreground service with a partial wake lock and notification progress.
- Local probe history (last 50 results) with shareable text reports.
- Material 3 Expressive styling: dynamic color, spring motion, corner-radius
  hierarchy, tonal surfaces, and a wavy progress indicator.
- English and Russian UI.
- No root, no JNI, no native libraries.

## Safety and limitations

- The first 1 MiB is used as a reference area and is preserved. Everything after
  it may be overwritten.
- The app only handles USB mass-storage devices that expose the SCSI
  bulk-only transport. USB Attached SCSI (UAS) devices are not supported.
- A drive must be at least roughly 1.1 MiB for a meaningful probe.
- Android must grant USB permission for the device.
- Long probes are I/O bound. A slow or fake drive can take a long time.
- A "genuine" verdict means the tested address space responded correctly. It is
  not a guarantee of flash quality or long-term reliability.

## Build

The project is built with GitHub Actions. The workflow is in
`.github/workflows/android.yml` and produces `app-debug.apk` as an artifact.

Requirements if you build locally:

- JDK 17
- Android SDK 35
- Gradle 8.9 (the wrapper is included)

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Install

1. Download the `f3-otg-debug-apk` artifact from a successful Actions run.
2. Allow installation from the file manager or browser if Android asks.
3. Connect a flash drive through an OTG adapter.
4. Grant USB permission when prompted.
5. Tap the drive, read the warning, acknowledge it, and start the probe.

## Project layout

```
app/src/main/java/dev/fourtexec/f3otg/
├── data/          Probe history storage (SharedPreferences + JSON)
├── probe/         Probe engine, F3 pattern, math, service, controller
├── ui/            Compose UI, screens, components, theme
└── usb/           USB Host, SCSI BOT transport, permission helper
```

The probe engine is pure Kotlin and can be unit-tested without a device. The USB
transport is isolated behind `UsbMassStorage`.

## Algorithm notes

The implementation follows the F3 probe flow:

- **Cache search:** write an exponentially growing suffix of the upper half,
  flush once, then read a probabilistic sample. If an earlier block was
  overwritten, the cache boundary is between the written suffix and the sample
  range.
- **Wrap search:** write one reference block at 1 MiB, flush, then read
  candidate addresses whose low bits match the reference block. A candidate that
  returns the reference block's offset reveals the wrap boundary.
- **Sampling:** write random samples in the remaining range, flush once, read
  them back, and bisect around the first bad block. The sample budget grows
  while no bad block is found, up to the selected profile limit.

Profiles:

| Profile  | Cache scan cap | Sample budget | Default timeout |
|----------|----------------|---------------|-----------------|
| Quick    | 32 MiB         | 256           | 10 s            |
| Balanced | 128 MiB        | 1024          | 10 s            |
| Thorough | 512 MiB        | 4096          | 15 s            |

The cache scan cap is the amount of data written per scan iteration. The actual
amount written before giving up is roughly twice the cap because the suffix
grows geometrically.

## License

GPL-3.0. See [LICENSE](LICENSE).

The probe algorithm is inspired by F3 by Michel Machado and contributors:
<https://github.com/AltraMayor/f3>.

## Disclaimer

This software is provided as-is, without warranty. Probing destroys data by
design. The authors are not responsible for lost data or damaged drives.
