# BLUETRACK  - your dynamic 2D pixel-dot map.

<p align="center">
  <img src="docs/bluetrack-logo.png" alt="BlueTrack project logo" width="180">
</p>

**BLUETRACK** is a real-time, offline Android positioning and traffic visualization application that transforms live device movement into a dynamic 2D pixel-dot map.

Imagine opening the application and watching your position appear as a green dot. Nearby tracked devices appear as blue dots, movement trails update in real time, and black markers highlight detected signal inconsistencies. Distance labels and proximity rings provide additional spatial information.

The application combines local positioning, nearby device communication, and sensor-assisted estimation to create a lightweight spatial tracking experience without internet connectivity.

## Aim

To develop an offline Android application that visualizes real-time location, nearby device proximity, and movement through a dynamic 2D pixel-dot map.

## Connectivity

- **Bluetooth Low Energy (BLE)** — Nearby device detection and proximity estimation.
- **GPS** — Live geographic positioning.
- **Wi-Fi Direct** — Local position sharing between BlueTrack devices.
- **Bluetooth** — Alternative peer synchronization.

## How It Works?

BlueTrack processes live device inputs and displays tracking information on a white, real-time pixel-dot map.

- **GPS Tracking** — Displays the current phone's location and movement.
- **Bluetooth Tracking** — Detects nearby BLE devices and estimates their distance.
- **Motion Sensor Fusion** — Uses accelerometer, gyroscope, and magnetometer-assisted readings to refine short-term GPS positioning.
- **Wi-Fi RTT** — Supports additional positioning corrections using compatible access points with usable location information.
- **Peer Synchronization** — Exchanges live positions between nearby BlueTrack devices.
- **Distance Estimation** — Displays estimated distances above tracked markers.
- **Distortion Detection** — Identifies inconsistencies between Bluetooth distance estimates and geographic distances.
- **Movement Analysis** — Calculates speed, direction, and local movement density.

- **Automatic Camera Framing:** Adjusts the view to include current tracks and nearby proximity rings.
- **Smooth Zoom and Pan:** Zooms out quickly as tracks spread and gradually zooms in as they come closer.
- **BLE Proximity Rings:** Shows approximate distance when a device's direction is unknown.

### Map Indicators

| Indicator | Meaning |
| --- | --- |
| 🟢 Green Dot | Current phone location |
| 🔵 Blue Dot | Other tracked devices |
| ⚫ Black Dot | Measured signal distortion |
| ⚪ Grey Dots | Previous movement points |
| Dashed Blue Ring | Estimated BLE proximity when direction is unknown |
| Blue Triangle | Detected stationary reference device |

The map updates continuously using live inputs. Automatic framing follows the current tracks and nearby range rings, smoothing camera movement to keep the view readable. Bluetooth proximity remains approximate when device coordinates or sufficient independent ranging measurements are unavailable.

## Purpose

To provide local real-time positioning and movement visualization for people, vehicles, and nearby devices.

BlueTrack also supports speed and movement density analysis to help identify potential congestion patterns through visual indicators based on observed movement.

## Technology Stack

- **Kotlin** — Native Android development.
- **Jetpack Compose** — Canvas rendering.
- **Android SensorManager** — Motion sensor integration.
- **Bluetooth APIs** — BLE scanning and local communication.
- **Android LocationManager** — GPS positioning.
- **WifiP2pManager** — Local Wi-Fi Direct discovery and synchronization.
- **Wi-Fi RTT API** — Optional compatible hardware ranging.
- **Coroutines & Flow** — Asynchronous measurement processing.
- **Foreground Service** — Continuous tracking.

## Platform

- **Operating System** — Android 8.0 and above.
- **Application Type** — Native Android.
- **Processing** — On-device.
- **Network Dependency** — Offline.

## License

BlueTrack is licensed under the GNU General Public License version 3 (GPLv3). See [LICENSE](LICENSE) for the full terms.
