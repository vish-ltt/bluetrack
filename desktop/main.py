"""BlueTrack Desktop — local GPS and BLE visualization."""
import asyncio
import json
import math
import queue
import socket
import sys
import threading
import time
import tkinter as tk
import uuid
from pathlib import Path

from tracking import Camera, distance_from_rssi, local_xy, nmea_fix

ROOT = Path(__file__).resolve().parent
BLUE = "#0066ff"


class Inputs:
    def __init__(self, config):
        self.config = config
        self.events = queue.Queue(maxsize=2048)
        self.stop = threading.Event()
        self.identity = uuid.uuid4().hex
        self.fix = None
        self.threads = []

    def emit(self, event):
        try:
            self.events.put_nowait(event)
        except queue.Full:
            pass

    def launch(self, fn):
        thread = threading.Thread(target=fn, daemon=True)
        thread.start()
        self.threads.append(thread)

    def start(self):
        if self.config.get("gps_port"):
            self.launch(self.gps)
        self.launch(self.ble)
        if self.config.get("local_sync", False):
            self.launch(self.sync)

    def gps(self):
        try:
            import serial
        except ImportError:
            print("Install pyserial to use a serial GPS receiver.")
            return
        while not self.stop.is_set():
            try:
                with serial.Serial(self.config["gps_port"],
                                   self.config.get("gps_baud", 9600), timeout=1) as port:
                    while not self.stop.is_set():
                        fix = nmea_fix(port.readline().decode("ascii", errors="ignore"))
                        if fix:
                            self.fix = (*fix, time.time())
                            self.emit(("gps", self.fix))
            except (OSError, serial.SerialException) as exc:
                print("GPS unavailable:", exc)
                self.stop.wait(3)

    def ble(self):
        try:
            from bleak import BleakScanner
        except ImportError:
            print("Install bleak to enable BLE scanning.")
            return

        async def scan():
            def found(device, advertisement):
                self.emit(("ble", device.address, advertisement.rssi, time.time()))

            while not self.stop.is_set():
                try:
                    async with BleakScanner(detection_callback=found):
                        while not self.stop.is_set():
                            await asyncio.sleep(.25)
                except Exception as exc:
                    print("Bluetooth unavailable:", exc)
                    await asyncio.sleep(3)
        asyncio.run(scan())

    def sync(self):
        port = int(self.config.get("sync_port", 47831))
        try:
            with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
                sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
                sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
                sock.bind(("", port))
                sock.settimeout(.25)
                next_send = 0
                while not self.stop.is_set():
                    now = time.time()
                    if now >= next_send:
                        fix = self.fix
                        if fix and 0 <= now - fix[2] < 10:
                            packet = json.dumps({"version": 1, "id": self.identity,
                                                 "lat": fix[0], "lon": fix[1],
                                                 "time": fix[2]}).encode()
                            sock.sendto(packet, ("255.255.255.255", port))
                        next_send = now + 1
                    try:
                        data, _ = sock.recvfrom(1024)
                        p = json.loads(data)
                        lat, lon, stamp = float(p["lat"]), float(p["lon"]), float(p["time"])
                        ident = str(p["id"])
                        if (p["version"] == 1 and len(ident) == 32 and
                                all(c in "0123456789abcdef" for c in ident) and
                                ident != self.identity and -90 <= lat <= 90 and
                                -180 <= lon <= 180 and 0 <= now - stamp < 15):
                            self.emit(("peer", ident, lat, lon, stamp))
                    except socket.timeout:
                        pass
                    except (ValueError, KeyError, TypeError, UnicodeError):
                        pass
        except OSError as exc:
            print("Local sync unavailable:", exc)


class Map:
    def __init__(self, root, inputs):
        self.root, self.inputs = root, inputs
        self.origin = None
        self.tracks = {}
        self.trails = {}
        self.ranges = {}
        self.camera = Camera()
        self.last = time.monotonic()
        root.title("BlueTrack")
        root.geometry("1000x720")
        root.configure(bg="white")
        self.logo = tk.PhotoImage(file=str(ROOT / "assets" / "logo.png")).subsample(12)
        self.icon = tk.PhotoImage(file=str(ROOT / "assets" / "icon.png"))
        root.iconphoto(True, self.icon)
        tk.Label(root, image=self.logo, bg="white").pack(pady=8)
        self.canvas = tk.Canvas(root, bg="white", highlightthickness=0)
        self.canvas.pack(fill="both", expand=True)
        root.protocol("WM_DELETE_WINDOW", self.close)
        self.tick()

    def close(self):
        self.inputs.stop.set()
        self.root.destroy()

    def track(self, ident, lat, lon, stamp):
        if self.origin is None:
            self.origin = (lat, lon)
        x, y = local_xy(self.origin, lat, lon)
        old = self.tracks.get(ident)
        if old and stamp <= old[2]:
            return
        self.tracks[ident] = (x, y, stamp)
        trail = self.trails.setdefault(ident, [])
        if not trail or math.hypot(x - trail[-1][0], y - trail[-1][1]) >= 1:
            trail.append((x, y, stamp))
            del trail[:-64]

    def tick(self):
        now = time.time()
        mono = time.monotonic()
        for _ in range(512):
            try:
                event = self.inputs.events.get_nowait()
            except queue.Empty:
                break
            if event[0] == "gps":
                self.track("self", *event[1])
            elif event[0] == "peer":
                self.track(*event[1:])
            elif event[0] == "ble":
                _, ident, rssi, stamp = event
                if -110 <= rssi <= -10:
                    distance = distance_from_rssi(rssi)
                    if .1 <= distance <= 100:
                        old = self.ranges.get(ident)
                        self.ranges[ident] = (distance if not old else .7 * old[0] + .3 * distance, stamp)
        self.tracks = {k: v for k, v in self.tracks.items() if now - v[2] < 30}
        self.trails = {k: [p for p in v if now - p[2] < 30]
                       for k, v in self.trails.items() if k in self.tracks}
        self.ranges = {k: v for k, v in self.ranges.items() if now - v[1] < 10}
        w, h = self.canvas.winfo_width(), self.canvas.winfo_height()
        points = [(v[0], v[1]) for v in self.tracks.values()]
        own = self.tracks.get("self", (0, 0, 0))
        radius = max((v[0] for v in self.ranges.values() if v[0] <= 30), default=0)
        if radius:
            points.extend([(own[0] - radius, own[1] - radius), (own[0] + radius, own[1] + radius)])
        self.camera.update(points, w, h, mono - self.last)
        self.last = mono
        self.draw(w, h, now, own)
        self.root.after(33, self.tick)

    def draw(self, w, h, now, own):
        c = self.canvas
        c.delete("all")
        project = lambda x, y: self.camera.project(x, y, w, h)
        for trail in self.trails.values():
            for x, y, _ in trail:
                px, py = project(x, y)
                c.create_oval(px-2, py-2, px+2, py+2, fill="#b3bac4", outline="")
        cx, cy = project(own[0], own[1])
        for i, (distance, _) in enumerate(sorted(self.ranges.values())[:6]):
            r = distance * self.camera.scale
            if 5 < r < max(w, h):
                c.create_oval(cx-r, cy-r, cx+r, cy+r, outline="#80aaff", dash=(4, 4))
                angle = .35 + i * .42
                c.create_text(cx+r*math.cos(angle), cy-r*math.sin(angle),
                              text=f"~{distance:.0f} m", fill="#555555")
        for ident, (x, y, _) in self.tracks.items():
            px, py = project(x, y)
            color = "#16a34a" if ident == "self" else BLUE
            r = 11 + 2 * math.sin(now * 3)
            c.create_oval(px-r, py-r, px+r, py+r, outline=color)
            c.create_oval(px-5, py-5, px+5, py+5, fill=color, outline="")
            distance = math.hypot(x-own[0], y-own[1])
            c.create_text(px, py-19, text=f"{distance:.0f} m", fill="#444444")


def main():
    config_dir = Path(sys.executable).resolve().parent if getattr(sys, "frozen", False) else ROOT
    config_path = config_dir / "config.json"
    config = json.loads(config_path.read_text(encoding="utf-8")) if config_path.exists() else {}
    inputs = Inputs(config)
    root = tk.Tk()
    Map(root, inputs)
    inputs.start()
    root.mainloop()


if __name__ == "__main__":
    main()

