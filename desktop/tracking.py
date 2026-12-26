"""Platform-independent measurements and camera calculations."""
from dataclasses import dataclass
from math import cos, exp, hypot, isfinite, log, radians, sin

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


def traffic_status(tracks, now):
    fresh = [p for p in tracks if 0 <= now-p[2] <= 10]
    if not fresh:
        return None
    neighbors = max(sum(hypot(x-a, y-b) <= 15 for j, (a, b, _) in enumerate(fresh)
                        if j != i) for i, (x, y, _) in enumerate(fresh))
    return "AWAKE" if neighbors >= 4 else "SLOW" if neighbors >= 2 else "GO"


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


def multilaterate(samples):
    """Estimate a stationary transmitter from independent receiver positions."""
    if len(samples) < 3:
        return None
    ax, ay, ar, _ = samples[0]
    xx = xy = yy = xb = yb = 0.0
    for x, y, r, _ in samples[1:]:
        dx, dy = 2 * (x - ax), 2 * (y - ay)
        b = ar * ar - r * r + x*x + y*y - ax*ax - ay*ay
        xx += dx*dx
        xy += dx*dy
        yy += dy*dy
        xb += dx*b
        yb += dy*b
    det = xx*yy - xy*xy
    if det < max(1e-6, (xx + yy)**2 * .0001):
        return None
    x, y = (xb*yy - yb*xy)/det, (yb*xx - xb*xy)/det
    errors = [abs(hypot(x-sx, y-sy)-r) for sx, sy, r, _ in samples]
    if any(error > max(5.0, r*.8) for error, (_, _, r, _) in zip(errors, samples)):
        return None
    return x, y


class BleRanging:
    def __init__(self):
        self.samples = {}

    def observe(self, ident, own, distance, stamp):
        if not own or abs(stamp - own[2]) > 5:
            return None
        samples = self.samples.setdefault(ident, [])
        samples[:] = [s for s in samples if stamp - s[3] < 30]
        x, y, _ = own
        if all(hypot(x-sx, y-sy) >= 2 for sx, sy, _, _ in samples):
            samples.append((x, y, distance, stamp))
            del samples[:-16]
        return multilaterate(samples)


class MotionAid:
    """Bounded GPS correction from an optional calibrated IMU stream."""
    def __init__(self):
        self.previous = None
        self.velocity = (0.0, 0.0)

    def estimate(self, x, y, stamp, imu):
        result = (x, y)
        if self.previous:
            px, py, t = self.previous
            dt = stamp-t
            if imu and 0.05 <= dt <= 2 and 0 <= stamp-imu[2] <= .5:
                east, north, _ = imu
                east, north = max(-3, min(3, east)), max(-3, min(3, north))
                vx, vy = self.velocity
                predicted = (px+vx*dt+.5*east*dt*dt, py+vy*dt+.5*north*dt*dt)
                if hypot(predicted[0]-x, predicted[1]-y) < 10:
                    result = (.75*x+.25*predicted[0], .75*y+.25*predicted[1])
            if .05 <= dt <= 2:
                vx, vy = (x-px)/dt, (y-py)/dt
                self.velocity = (vx, vy) if hypot(vx, vy) < 60 else (0.0, 0.0)
        self.previous = (*result, stamp)
        return result


def horizontal_acceleration(forward, heading, stamp):
    if not all(isfinite(v) for v in (forward, heading, stamp)):
        return None
    if abs(forward) > 20 or not 0 <= heading < 360:
        return None
    angle = radians(heading)
    return forward*sin(angle), forward*cos(angle), stamp
