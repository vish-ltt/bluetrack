# BlueTrack

BlueTrack is a native Kotlin and Jetpack Compose Android project for a live, offline, 2D dot map. The header and launcher icon use the supplied BlueTrack logo. No map tiles, seeded positions, demo mode, stored maps or Internet permission are included.

## Build

Install JDK 17, Android SDK platform 37.0 and Android Build Tools 36.0.0. Set ANDROID_HOME or open the project in Android Studio to configure local.properties.

    ./gradlew testDebugUnitTest assembleDebug

On Windows use gradlew.bat. The APK is generated under app/build/outputs/apk/debug/. GitHub Actions runs the same tests and build and uploads the debug APK. Building requires access to dependency repositories. The installed app does not use Internet access.

## Runtime and permissions

Launch the app while location, Bluetooth and Wi-Fi are enabled. Android requests precise location, Bluetooth scan/connect/advertise on API 31+, and nearby Wi-Fi and notifications on API 33+. Grant precise location to start tracking. Android displays a foreground-service notification. The screen has no controls. Stop the service using Android's active-app controls or stop the app in system settings. The map exists only in memory and is cleared when the service stops or the process ends.

## Pipeline

The foreground service receives GPS_PROVIDER fixes, BLE advertisements and peer packets. A bounded SharedFlow carries timestamped events to a single background processing lane. Sequence gaps count dropped events in memory. The first location establishes an east/north origin. The local phone GPS fix is used internally as a reference for estimating other devices and is displayed as a blue GPS dot with a pulsing ring and a fading trail. Its fresh position is shared with peers so they can see it as another device. Peers exchange origin IDs and converge on the lowest observed origin ID, rebasing existing tracks when necessary.

BLE RSSI is smoothed and converted to approximate distance with a log-distance model. Multilateration needs at least three non-collinear receiver positions and assumes a stationary transmitter. A single advertisement supplies no bearing. Unresolved observations are withheld. BlueTrack advertisements include a session identifier so matching BLE and peer position estimates can be combined using inverse-variance weighting. Ordinary advertisers lack a known geographic position until sufficient measurements exist. RSSI is noisy and advertised transmit power is not calibrated one-meter RSSI.

MapStore holds current tracks, bounded trails, stationary candidates and measured signal anomalies. Every displayed point derives from a timestamped source. Debug Logcat entries tagged BlueTrack record accepted measurements. Tracks expire after 30 seconds. Trail tint uses observed density and speed. A triangle requires repeated low-uncertainty observations within two meters over at least 20 seconds. Repeated disagreement between BLE range and peer GPS distance is logged. It does not establish the position or shape of a wall, so no obstacle outlines are drawn from this evidence.

The Compose Canvas projects the current snapshot and applies age-based fading. No input leaves the map white.

## Local peer sync

WifiP2pManager discovers and advertises BlueTrack DNS-SD services. The versioned binary packet is encoded in bounded TXT records and republished periodically. It contains the sender, sequence, shared origin and up to six current tracks. The receiver converts coordinates into the agreed frame and retains newer timestamps. Device clocks should be reasonably aligned. The discovery records contain nearby location data and can be observed by other nearby devices.

Android requires INTERNET permission for ordinary TCP/UDP sockets, even on a local Wi-Fi Direct group. To preserve the explicit no-INTERNET requirement this implementation exchanges data through service discovery records and does not form a socket group. See https://developer.android.com/develop/connectivity/wifi/wifi-direct . Bluetooth RFCOMM provides a fallback using already bonded devices. Pair them in Android system settings beforehand. Transport support depends on device hardware and vendor behavior.

## Real-device test plan

1. Install and grant permissions on a phone. With location and Bluetooth disabled, confirm the map is empty and only the header is visible.
2. Enable location outdoors. Confirm the phone appears as a blue GPS dot and its trail updates while moving. A second BlueTrack phone can display its shared position. Inspect BlueTrack Logcat entries for timestamps and sources.
3. Enable BLE near a stationary advertiser. Walk a non-collinear route. Check that an estimated dot appears only after sufficient consistent ranges. A single RSSI reading cannot determine bearing.
4. Install on two phones with Wi-Fi and location enabled. Keep both apps running. Check for PEER entries in Logcat and compare geographic tracks. Verify no Internet connection is needed.
5. Pair the phones in Android settings, disable Wi-Fi, and repeat to check RFCOMM fallback.
6. Stop the app through Android's active-app controls. Relaunch and confirm old tracks are gone.

## Validation and limits

Unit tests cover distance, geographic conversion, multilateration, weighting, distortion thresholds, aging, timestamp merging, motion and packet decoding. Synthetic inputs exist only in unit tests.

Real-device behavior, radio ranging accuracy and cross-vendor service discovery require validation. A moving arbitrary BLE transmitter cannot be located reliably from a single receiver's RSSI. GPS loss prevents new geographically anchored ranging. The platform GPS provider is used to avoid dependence on network-assisted location services. The app does not infer building geometry from signal anomalies.
## License

BlueTrack is licensed under GNU GPL version 3 only (GPL-3.0-only). See [LICENSE](LICENSE).


