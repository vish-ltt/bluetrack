import unittest
from tracking import (Camera, MotionAid, distance_from_rssi, horizontal_acceleration,
                      local_xy, multilaterate, nmea_fix, traffic_status)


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

    def test_multilateration(self):
        p = multilaterate([(0, 0, 5, 1), (6, 0, 5, 2), (0, 8, 5, 3)])
        self.assertAlmostEqual(p[0], 3)
        self.assertAlmostEqual(p[1], 4)
        self.assertIsNone(multilaterate([(0, 0, 1, 1), (1, 0, 1, 2), (2, 0, 1, 3)]))

    def test_motion(self):
        a = horizontal_acceleration(1, 90, 2)
        self.assertAlmostEqual(a[0], 1)
        self.assertAlmostEqual(a[1], 0)
        motion = MotionAid()
        self.assertEqual(motion.estimate(0, 0, 1, None), (0, 0))
        self.assertEqual(motion.estimate(1, 0, 2, None), (1, 0))

    def test_traffic(self):
        self.assertIsNone(traffic_status([], 100))
        self.assertEqual(traffic_status([(0, 0, 100)], 100), "GO")
        self.assertEqual(traffic_status([(i, 0, 100) for i in range(3)], 100), "SLOW")
        self.assertEqual(traffic_status([(i, 0, 100) for i in range(5)], 100), "AWAKE")


if __name__ == "__main__":
    unittest.main()
