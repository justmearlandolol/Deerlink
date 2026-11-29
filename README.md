# DeerLink

An **experimental native Android** Bluetooth audio idle monitor, built with Java and a Rust state machine through JNI. No account, network connection, analytics or microphone permission. The interface follows the supplied DeerLink reference; it supports light and dark system themes.

## Important limitations — read before using

- **Automatic disconnection is not implemented.** The public Android Bluetooth profile APIs for ordinary apps do not provide a general disconnect operation for arbitrary already-paired headsets. Companion Device Manager can associate a companion device, but association does not grant an ordinary app a general A2DP/headset disconnect API. DeerLink never uses hidden APIs, reflection, root or disables Bluetooth. The “No, I'm busy” action shows a failure/manual-disconnect notification linking to Bluetooth settings. No successful-disconnection notification is emitted without verification. This critical feature remains incomplete and **has not been verified on Redmi 14 / HyperOS**.
- Android's `AudioPlaybackConfiguration.getAudioDeviceInfo()` is documented as never having been populated. DeerLink therefore cannot reliably associate other apps' active playback with a particular output. It conservatively treats **any** active playback as activity while a Bluetooth audio output is connected. Connected outputs are not proof of the current route. When multiple outputs are present, the first Bluetooth audio output is monitored; there is no device picker. A system sound can reset the timer.
- Idle time is based on `elapsedRealtime`, with an inexact allow-while-idle alarm for the deadline. Android may delay alarms and notifications. Playback/device callbacks and the foreground service must continue running for continuous observation; if the process restarts, DeerLink intentionally resets the interval rather than treating an unobserved gap as idle. After reboot, force-stop, revoked permissions, or a vendor kill, open the app and restart monitoring. No uninterrupted background operation is promised.
- HyperOS may restrict background services. In app info, optionally set Battery saver to “No restrictions” and enable Autostart if available; exact labels vary. These are user-controlled, not changed by the app. The utility remains usable with default battery settings, though monitoring may be interrupted.
- Android notification permissions and both DeerLink notification channels must remain enabled; otherwise reminders may not be visible. Foreground service notifications may also be controlled by the OS. The app does not request exact-alarm or wake-lock privileges.

References: [BluetoothHeadset public API](https://developer.android.com/reference/android/bluetooth/BluetoothHeadset), [Companion device pairing](https://developer.android.com/develop/connectivity/bluetooth/companion-device-pairing), [AudioPlaybackConfiguration](https://developer.android.com/reference/android/media/AudioPlaybackConfiguration#getAudioDeviceInfo()), [foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types), [Doze and app standby](https://developer.android.com/training/monitoring-device-state/doze-standby).

## Build

Requirements: Android Studio with JDK 17, Android SDK platform 35, build tools 35.0.0, NDK 27.2.12479018, Rust 1.83.0 with `aarch64-linux-android`, and Gradle 8.9 (wrapper included). Set `ANDROID_HOME` to the SDK directory. Example on Linux x86-64:

```sh
rustup target add aarch64-linux-android
export NDK="$ANDROID_HOME/ndk/27.2.12479018"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android26-clang"
cargo test --manifest-path core/Cargo.toml --locked
cargo build --manifest-path core/Cargo.toml --locked --release --target aarch64-linux-android
mkdir -p app/src/main/jniLibs/arm64-v8a
cp core/target/aarch64-linux-android/release/libdeerlink_core.so app/src/main/jniLibs/arm64-v8a/
./gradlew testReleaseUnitTest lintRelease assembleRelease
```

Only arm64-v8a is built in this configuration (appropriate for the intended phone, but confirm the device ABI). Build the Rust library before launching from Android Studio, including for debug builds. Release output is `app/build/outputs/apk/release/app-release-unsigned.apk`. An unsigned APK cannot be installed until signed; use `assembleDebug` for a locally debug-signed APK. No signing secrets are stored here. Add other ABIs and their NDK linkers before supporting other devices.

CI runs Rust tests, Android JVM unit tests, lint and the unsigned release build, verifies the APK exists, and uploads it as an Actions artifact. The workflow does not publish a GitHub Release or sign a production APK.

## Usage

Open DeerLink, review the setup explanation, grant Bluetooth and notifications, then enable monitoring. Default idle timeout is 20 minutes; a 1-minute option is available for development. Confirmation “Yes” starts a one-minute grace period, then a new full idle period. “No” opens the manual-disconnect path. Stop monitoring using the app or persistent notification.

## Validation status

This initial implementation has **not** been compiled or run on an Android device in the current environment. The Rust and Android JVM tests, lint, release build, CI workflow, screen-off operation, callbacks, notification actions, process recreation, reconnection, and manual fallback still require execution and device testing. In particular no automatic disconnect is claimed. Do not treat the project as production-ready or merge it until required checks and critical functionality are verified.
