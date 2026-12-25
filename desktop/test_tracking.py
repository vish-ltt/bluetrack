import unittest
from tracking import Camera, distance_from_rssi, local_xy, nmea_fix


class TrackingTests(unittest.TestCase):
    def test_distance(self):
        self.assertAlmostEqual(distance_from_rssi(-59), 1)
        self.assertGreater(distance_from_rssi(-79), 1)

    def test_origin(self):
        self.assertEqual(local_xy((51, -1), 51, -1), (0, 0))
        self.assertGreater(local_xy((51, -1), 51.001, -1)[1], 0)

    def test_nmea(self):
        payload = "GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,"
        checksum = 0
        for char in payload:
            checksum ^= ord(char)
        fix = nmea_fix(f"${payload}*{checksum:02X}")
        self.assertAlmostEqual(fix[0], 48.1173, places=4)
        self.assertIsNone(nmea_fix(f"${payload}*00"))

    def test_camera(self):
        camera = Camera()
        camera.update([(0, 0)], 1000, 600, .03)
        initial = camera.scale
        camera.update([(0, 0), (1000, 0)], 1000, 600, .03)
        self.assertLess(camera.scale, initial)
        self.assertGreater(camera.scale, .78)


if __name__ == "__main__":
    unittest.main()
