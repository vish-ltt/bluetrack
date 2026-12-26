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

from tracking import (BleRanging, Camera, MotionAid, distance_from_rssi,
                      horizontal_acceleration, local_xy, nmea_fix, traffic_status)

ROOT = Path(__file__).resolve().parent
BLUE = "#0066ff"


class Inputs:
    def __init__(self, config):
        self.config = config
        self.events = queue.Queue(maxsize=2048)
        self.stop = threading.Event()
        self.identity = uuid.uuid4().hex
        self.fix = None
        self.imu = None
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
        if self.config.get("imu_port"):
            self.launch(self.motion)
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

    def motion(self):
        try:
            import serial
        except ImportError:
            return
        while not self.stop.is_set():
            try:
                with serial.Serial(self.config["imu_port"], self.config.get("imu_baud", 115200),
                                   timeout=1) as port:
                    while not self.stop.is_set():
                        try:
                            packet = json.loads(port.readline())
                            self.imu = horizontal_acceleration(float(packet["forward_mps2"]),
                                                               float(packet["heading_deg"]), time.time())
                        except (ValueError, KeyError, TypeError, UnicodeError):
                            pass
            except (OSError, serial.SerialException) as exc:
                print("Motion sensor unavailable:", exc)
                self.stop.wait(3)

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
        self.ranging = BleRanging()
        self.motion = MotionAid()
        self.stationary = {}
        self.distortion = []
        self.congestion = {}
        self.camera = Camera()
        self.last = time.monotonic()
        root.title("BlueTrack")
        root.geometry("1000x720")
        root.configure(bg="white")
        self.logo = tk.PhotoImage(file=str(ROOT / "assets" / "wordmark.png")).subsample(10)
        self.icon = tk.PhotoImage(file=str(ROOT / "assets" / "icon.png"))
        root.iconphoto(True, self.icon)
        tk.Label(root, image=self.logo, bg="white").pack(pady=6)
        self.status = tk.Label(root, bg="white", font=("TkDefaultFont", 14, "bold"))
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
        if ident == "self":
            x, y = self.motion.estimate(x, y, stamp, self.inputs.imu)
        self.track_xy(ident, x, y, stamp)

    def track_xy(self, ident, x, y, stamp):
        old = self.tracks.get(ident)
        if old and stamp <= old[2]:
            return
        self.tracks[ident] = (x, y, stamp)
        if ident != "self" and not ident.startswith("ble:"):
            first = self.stationary.get(ident)
            if not first or math.hypot(x-first[0], y-first[1]) > 2:
                self.stationary[ident] = (x, y, stamp)
        speed = (math.hypot(x-old[0], y-old[1]) / max(.1, stamp-old[2])) if old else 0
        density = sum(math.hypot(x-v[0], y-v[1]) < 15 for v in self.tracks.values())
        self.congestion[ident] = min(1, density / 5) * (1 - min(1, speed / 8))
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
                        own = self.tracks.get("self")
                        pos = self.ranging.observe(ident, own, self.ranges[ident][0], stamp)
                        if pos:
                            self.track_xy("ble:" + ident, *pos, stamp)
                            residual = abs(math.hypot(pos[0]-own[0], pos[1]-own[1]) - distance)
                            if residual > max(10, distance * .8) and not self.distortion:
                                self.distortion.append((own[0], own[1], stamp))
        self.tracks = {k: v for k, v in self.tracks.items() if now - v[2] < 30}
        self.trails = {k: [p for p in v if now - p[2] < 30]
                       for k, v in self.trails.items() if k in self.tracks}
        self.ranges = {k: v for k, v in self.ranges.items() if now - v[1] < 10}
        self.distortion = [p for p in self.distortion if now-p[2] < 30]
        self.stationary = {k: v for k, v in self.stationary.items() if k in self.tracks}
        self.ranging.samples = {k: v for k, v in self.ranging.samples.items() if k in self.ranges}
        w, h = self.canvas.winfo_width(), self.canvas.winfo_height()
        points = [(v[0], v[1]) for v in self.tracks.values()]
        own = self.tracks.get("self", (0, 0, 0))
        radius = max((v[0] for k, v in self.ranges.items()
                      if v[0] <= 30 and "ble:" + k not in self.tracks), default=0)
        if radius:
            points.extend([(own[0] - radius, own[1] - radius), (own[0] + radius, own[1] + radius)])
        self.camera.update(points, w, h, mono - self.last)
        self.last = mono
        self.draw(w, h, now, own)
        self.root.after(33, self.tick)

    def draw(self, w, h, now, own):
        c = self.canvas
        c.delete("all")
        status = traffic_status(list(self.tracks.values()), now)
        alert = {"SLOW": "#eab308", "AWAKE": "#dc2626"}.get(status)
        if status:
            self.status.configure(text=status, fg=alert or "#16a34a")
            if not self.status.winfo_manager():
                self.status.pack(before=self.canvas, pady=("1.5c", 0))
        else:
            self.status.pack_forget()
        project = lambda x, y: self.camera.project(x, y, w, h)
        for ident, trail in self.trails.items():
            for x, y, stamp in trail:
                px, py = project(x, y)
                tint = self.congestion.get(ident, 0)
                fade = min(1, max(0, (now-stamp)/30))
                rgb = (179+58*tint, 186-66*tint, 196-137*tint)
                color = "#{:02x}{:02x}{:02x}".format(*(int(v+(255-v)*fade) for v in rgb))
                c.create_oval(px-2, py-2, px+2, py+2, fill=alert or color, outline="")
        for x, y, _ in self.distortion:
            px, py = project(x, y)
            c.create_oval(px-2, py-2, px+2, py+2, fill="black", outline="")
        cx, cy = project(own[0], own[1])
        unresolved = [v for k, v in self.ranges.items() if "ble:" + k not in self.tracks]
        for i, (distance, _) in enumerate(sorted(unresolved)[:6]):
            r = distance * self.camera.scale
            if 5 < r < max(w, h):
                c.create_oval(cx-r, cy-r, cx+r, cy+r, outline="#80aaff", dash=(4, 4))
                angle = .35 + i * .42
                c.create_text(cx+r*math.cos(angle), cy-r*math.sin(angle),
                              text=f"~{distance:.0f} m", fill="#555555")
        for ident, (x, y, stamp) in self.tracks.items():
            px, py = project(x, y)
            color = ({"SLOW": "#ff69b4", "AWAKE": "#38bdf8"}.get(status, "#16a34a")
                     if ident == "self" else alert or BLUE)
            r = 11 + 2 * math.sin(now * 3)
            anchor = self.stationary.get(ident)
            if anchor and stamp-anchor[2] >= 20:
                c.create_polygon(px, py-7, px+7, py+6, px-7, py+6, fill=color)
            else:
                c.create_oval(px-r, py-r, px+r, py+r, outline=color)
                c.create_oval(px-5, py-5, px+5, py+5, fill=color, outline="")
            if "self" in self.tracks:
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


