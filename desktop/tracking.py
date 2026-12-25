"""Platform-independent measurements and camera calculations."""
from dataclasses import dataclass
from math import cos, exp, hypot, isfinite, log, radians

EARTH = 6371000.0


def nmea_fix(line):
    """Read a valid NMEA GGA fix, including checksum validation."""
    try:
        payload, checksum = line.strip().split("*")
        if not payload.startswith("$") or len(checksum) != 2:
            return None
        value = 0
        for char in payload[1:]:
            value ^= ord(char)
        if value != int(checksum, 16):
            return None
        fields = payload[1:].split(",")
        if not fields[0].endswith("GGA") or int(fields[6]) <= 0:
            return None
        def coordinate(raw, direction, positive, negative):
            number = float(raw)
            degrees = int(number // 100)
            minutes = number - degrees * 100
            if not 0 <= minutes < 60 or direction not in (positive, negative):
                raise ValueError()
            return (degrees + minutes / 60) * (1 if direction == positive else -1)
        lat = coordinate(fields[2], fields[3], "N", "S")
        lon = coordinate(fields[4], fields[5], "E", "W")
        if not (-90 <= lat <= 90 and -180 <= lon <= 180):
            return None
        return lat, lon
    except (ValueError, IndexError, OverflowError):
        return None


def local_xy(origin, lat, lon):
    lat0, lon0 = origin
    delta = (lon - lon0 + 180) % 360 - 180
    return EARTH * radians(delta) * cos(radians(lat0)), EARTH * radians(lat - lat0)


def distance_from_rssi(rssi, tx=-59):
    return 10 ** ((tx - rssi) / 22.0)


@dataclass
class Camera:
    x: float = 0.0
    y: float = 0.0
    scale: float = 3.0
    initialized: bool = False

    def update(self, points, width, height, dt):
        if not points or width < 2 or height < 2:
            self.initialized = False
            return
        xs, ys = zip(*points)
        tx, ty = (min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2
        target = min(3.0, width * .78 / max(12, max(xs) - min(xs)),
                     height * .76 / max(12, max(ys) - min(ys)))
        if not self.initialized:
            self.x, self.y, self.scale = tx, ty, target
            self.initialized = True
            return
        dt = min(max(dt, .001), .1)
        pan = 1 - exp(-dt / .25)
        zoom = 1 - exp(-dt / (.18 if target < self.scale else .8))
        self.x += (tx - self.x) * pan
        self.y += (ty - self.y) * pan
        self.scale = exp(log(self.scale) + (log(target) - log(self.scale)) * zoom)

    def project(self, x, y, width, height):
        return width / 2 + (x - self.x) * self.scale, height / 2 - (y - self.y) * self.scale
