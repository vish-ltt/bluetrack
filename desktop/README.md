# BlueTrack Desktop

An offline desktop companion for local vehicle movement visualization and
Bluetooth proximity monitoring. The map uses the BlueTrack logo, green local
position, blue peer positions, distance labels, fading trails, and smooth
automatic framing. No simulated positions are displayed.

## Requirements

- Python 3.11 or newer with Tkinter
- Bluetooth LE adapter for proximity scanning
- A serial NMEA GPS receiver for geographic positions
- Optional local network for desktop-to-desktop position sharing

Many laptops do not contain GPS hardware. Connect a compatible USB or serial
GPS receiver and set its port before expecting a geographic position.

## Run

From this directory on Windows PowerShell

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
Copy-Item config.example.json config.json
notepad config.json
.\.venv\Scripts\python.exe main.py
```

Set `gps_port` to the receiver's serial port (for example, `COM4`) and
`gps_baud` to its configured baud rate. Leave the port empty for BLE-only
proximity viewing. On Linux or macOS, use the receiver's serial device path
and the virtual environment's `bin/python`.

## Local synchronization

Set `local_sync` to `true` in `config.json` on each participating desktop
on the same local network. Each instance broadcasts its fresh GPS fix once
per second and displays received fixes for up to 30 seconds. Use only on a
trusted network with participants' consent. Broadcast packets contain
location data and are not authenticated or encrypted. Network policies may
block broadcasts.

This desktop protocol is separate from the Android Wi-Fi Direct/Bluetooth
protocol. Desktop and Android instances do not currently exchange positions.
Wi-Fi RTT correction is not implemented on desktop. Optional motion assistance
accepts a calibrated external IMU serial stream. Set `imu_port` and
`imu_baud` in the configuration. Each line must be JSON containing
`forward_mps2` (gravity-compensated forward acceleration in m/s²) and
`heading_deg` (true-north heading, clockwise). Leave the port empty if
no compatible sensor is available. The sensor must be mounted facing the
direction of travel. GPS remains the position reference.

## Windows executable

```powershell
.\build-windows.ps1
```

The executable is written to `dist/BlueTrack.exe`. Place `config.json`
beside the executable to configure GPS and local synchronization.

## Interpretation

BLE rings show approximate RSSI-based distance. They do not establish a
device's direction or identity. Blue dots require a position shared by a
participating desktop or a consistent multilateration estimate for a stationary
transmitter. Multilateration requires several non-collinear GPS receiver
positions. Without GPS, proximity rings are relative to the
receiver and do not represent geographic coordinates. GPS and Bluetooth
accuracy depend on hardware and surroundings. Traffic forecasting and
building reconstruction are not implemented.

The map also displays stationary markers, movement-density trail tints,
and measured range inconsistencies. The camera follows the Android edition's
smooth framing behavior. Hardware capabilities and available inputs determine
which markers can be shown.

## Tests and license

```bash
python -m unittest -v
```

Licensed under GNU GPLv3. See [LICENSE](LICENSE).

## Traffic status

The map shows GO, SLOW, or AWAKE below the logo using the same local
15-meter track-density thresholds as Android. SLOW starts at two other
fresh tracks and AWAKE at four. The status is an experimental indicator.

The local marker is green in GO, pink in SLOW, and sky blue in AWAKE.
Peer markers are blue, yellow, and red respectively.
