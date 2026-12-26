# BLUETRACK - Traffic Visualizer

<p align="center">
  <img src="docs/bluetrack-logo.png" alt="BlueTrack project logo" width="180">
</p>

**BLUETRACK** is an offline Android traffic visualizer for local vehicle tracking and movement analysis. It turns live positions from participating devices into a dynamic 2D pixel-dot map, helping users observe movement, proximity, and emerging patterns in local traffic.

The map displays your position in green and other tracked devices in blue. Movement trails, distance labels, and automatic camera framing keep nearby activity visible as vehicles move.

## Traffic Visualizer Preview

<p align="center">
  <img src="docs/traffic-status-mockup.png" alt="BlueTrack GO and SLOW traffic status screens side by side" width="100%">
</p>

The preview combines the GO and SLOW screens, showing the status label,
distance annotations, proximity rings, and color-coded tracking markers.

## Aim

To provide a lightweight, offline view of vehicle movement and local traffic density using live positions shared by participating Android devices.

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

## Live Traffic Status

The status appears below the logo when fresh positioned tracks are available.

- **GO**: Green local marker and blue peer markers for low observed density.
- **SLOW**: Pink local marker and yellow peer markers when at least two other fresh tracks are within 15 meters of a track.
- **AWAKE**: Sky-blue local marker and red peer markers when at least four other fresh tracks are within 15 meters of a track.

The highest local density determines the shared display status. These are
experimental proximity indicators, not verified road congestion or driving
instructions. Unpositioned BLE rings do not count as vehicles.

## Purpose

BlueTrack is designed for local vehicle tracking and exploratory traffic analysis.

- **Vehicle Tracking:** Visualize the positions and recent movement trails of participating vehicles carrying BlueTrack phones.
- **Traffic Analysis:** Observe speed, heading, and local movement density to identify possible slowdowns and congestion patterns.
- **Local Coordination:** View nearby participating devices over local wireless links when internet access is unavailable.
- **Mobility Research:** Explore movement patterns and positioning behavior using live sensor data.

Traffic indicators are based on observed tracks. BlueTrack does not currently provide validated congestion forecasts, road-network routing, or remote fleet management. Bluetooth proximity is approximate when a device does not share coordinates.

## Everyday Use Cases

- **Local vehicle coordination:** View nearby participating vehicles during campus shuttles, site visits, or small convoys.
- **Traffic observation:** Explore movement trails and local density around a group of participating devices.
- **Busy-area awareness:** Review the GO, SLOW, and AWAKE indicators as experimental proximity signals.
- **Incoming-call replies:** On supported Android phones, automatically send "I am in traffic" to an incoming caller during SLOW or AWAKE after setup.
- **Offline field work:** Visualize participating devices where internet connectivity is limited.

Traffic status is based on nearby tracked positions. It does not establish
road conditions or whether the user is driving. Do not rely on it for
safety-critical driving decisions.

## Data Privacy

- **Local processing:** Map state is held in memory and cleared when tracking stops. The app does not require an internet permission or cloud service.
- **Local sharing:** Wi-Fi Direct discovery records and Bluetooth synchronization can share live locations with nearby participants. Discovery records may be visible to other nearby devices. Share only with people who consent.
- **Device permissions:** Location, Bluetooth, nearby Wi-Fi, and foreground-service permissions support tracking. Android requests contacts permission so call screening can receive calls from contacts.
- **Automatic SMS:** The Android call-screening role and SMS permission are optional and required only for the traffic reply. The recipient and message pass through the phone's SMS service and carrier. SMS charges may apply.
- **Device logs:** Debug logs may contain measurement details and positions. Avoid sharing logs containing personal location data.
- **Desktop:** Optional local-network synchronization broadcasts positions on the local network. Enable it only on a trusted network with participants' consent.

The automatic reply can be stopped by revoking SMS permission or the call-screening role in Android settings. The feature requires Android 10 or newer and does not run on desktop.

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

## Desktop Edition

A separate [BlueTrack Desktop](desktop/README.md) 
## Incoming Call Traffic Message (Optional)

On Android 10+, BlueTrack can send "I am in traffic" to an incoming caller
when the live status is SLOW or AWAKE. The call proceeds normally. Replies to
the same number are limited to once per minute.

**SMS access is optional.** If you prefer not to grant it, decline the
permission and continue using GPS, Bluetooth, and the traffic map. The
automatic reply will be unavailable until Android grants the required
permissions and call-screening role.

BlueTrack requests permission to **send** the fixed traffic reply. It does not
request permission to read incoming SMS, OTPs, banking messages, or message
history. Contacts permission allows Android to pass calls from saved contacts
to the call-screening service. Calls without an available telephone number
are skipped.

SMS charges may apply. Android or the installer may restrict SMS permission
even if you wish to enable the feature. The automatic reply is unavailable on
desktop.
