package com.pclabel.camera;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KittiCalibParserTest {
    private static final String KITTI_CALIB = """
            P0: 721.5377 0.0 609.5593 0.0 0.0 721.5377 172.854 0.0 0.0 0.0 1.0 0.0
            P1: 721.5377 0.0 609.5593 -387.574 0.0 721.5377 172.854 0.0 0.0 0.0 1.0 0.0
            P2: 721.5377 0.0 609.5593 44.85728 0.0 721.5377 172.854 0.2163791 0.0 0.0 1.0 0.002745884
            P3: 721.5377 0.0 609.5593 -339.039 0.0 721.5377 172.854 0.2163791 0.0 0.0 1.0 0.002745884
            R0_rect: 0.9999239 0.00983776 -0.007445048 -0.009869795 0.9999421 -0.004278459 0.007402527 0.004351614 0.9999631
            Tr_velo_to_cam: 0.007533745 -0.9999714 -0.000616602 -0.004069766 0.01480249 0.0007280733 -0.9998902 -0.07631618 0.9998621 0.01482205 0.007480065 -0.2717806
            Tr_imu_to_velo: 0.9999976 0.0007553821 -0.002090381 -2.063246 0.0007560906 0.9999996 -0.00003455066 0.01909283 0.002090294 0.00003612127 0.9999978 0.03763434
            """;

    @Test
    void parsesAllProjectionCameras() {
        List<KittiCalibParser.ParsedCamera> cameras = KittiCalibParser.parse(KITTI_CALIB);
        assertEquals(4, cameras.size());
        assertEquals("image_0", cameras.get(0).name());
        assertEquals("image_2", cameras.get(2).name());
        assertEquals(721.5377, cameras.get(2).intrinsics()[0][0], 1e-6);
    }

    @Test
    void foldedExtrinsicsMatchKittiProjectionExactly() {
        List<KittiCalibParser.ParsedCamera> cameras = KittiCalibParser.parse(KITTI_CALIB);
        KittiCalibParser.ParsedCamera camera = cameras.get(2);
        double[][] p = kittiProjection();
        double[][] r0 = kittiR0();
        double[][] tr = kittiTr();

        double[][] samples = {
                {5.0, 0.4, 0.0},
                {-12.3, 3.1, 1.7},
                {30.0, -8.0, -1.2},
                {2.0, -1.0, 2.4}
        };
        for (double[] x : samples) {
            double[] rect = multiply(r0, apply(tr, x));
            double[] expected = project(p, rect);
            double[] actual = projectK(camera.intrinsics(), camera.extrinsics(), x);
            assertEquals(expected[0], actual[0], 1e-6, "u mismatch for " + java.util.Arrays.toString(x));
            assertEquals(expected[1], actual[1], 1e-6, "v mismatch for " + java.util.Arrays.toString(x));
        }
    }

    @Test
    void rotTransVariantMatchesTwelveValueVariant() {
        String rotTrans = KITTI_CALIB.replace(
                "Tr_velo_to_cam: 0.007533745 -0.9999714 -0.000616602 -0.004069766 "
                        + "0.01480249 0.0007280733 -0.9998902 -0.07631618 "
                        + "0.9998621 0.01482205 0.007480065 -0.2717806",
                "Tr_velo_to_cam_rot: 0.007533745 -0.9999714 -0.000616602 "
                        + "0.01480249 0.0007280733 -0.9998902 "
                        + "0.9998621 0.01482205 0.007480065\n"
                        + "Tr_velo_to_cam_trans: -0.004069766 -0.07631618 -0.2717806");
        KittiCalibParser.ParsedCamera a = KittiCalibParser.parse(KITTI_CALIB).get(2);
        KittiCalibParser.ParsedCamera b = KittiCalibParser.parse(rotTrans).get(2);
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                assertEquals(a.extrinsics()[r][c], b.extrinsics()[r][c], 1e-9);
            }
        }
    }

    @Test
    void missingRectificationUsesIdentity() {
        String text = """
                P2: 500 0 320 10 0 500 240 0 0 0 1 0
                Tr_velo_to_cam: 1 0 0 0 0 1 0 0 0 0 1 0
                """;
        KittiCalibParser.ParsedCamera camera = KittiCalibParser.parse(text).get(0);
        assertEquals(1.0, camera.extrinsics()[0][0], 1e-9);
        assertEquals(0.02, camera.extrinsics()[0][3], 1e-9);
        assertTrue(camera.intrinsics()[0][0] == 500);
    }

    private static double[][] kittiProjection() {
        return new double[][]{
                {721.5377, 0, 609.5593, 44.85728},
                {0, 721.5377, 172.854, 0.2163791},
                {0, 0, 1, 0.002745884}
        };
    }

    private static double[][] kittiR0() {
        return new double[][]{
                {0.9999239, 0.00983776, -0.007445048},
                {-0.009869795, 0.9999421, -0.004278459},
                {0.007402527, 0.004351614, 0.9999631}
        };
    }

    private static double[][] kittiTr() {
        return new double[][]{
                {0.007533745, -0.9999714, -0.000616602, -0.004069766},
                {0.01480249, 0.0007280733, -0.9998902, -0.07631618},
                {0.9998621, 0.01482205, 0.007480065, -0.2717806}
        };
    }

    private static double[] apply(double[][] t, double[] x) {
        return new double[]{
                t[0][0] * x[0] + t[0][1] * x[1] + t[0][2] * x[2] + t[0][3],
                t[1][0] * x[0] + t[1][1] * x[1] + t[1][2] * x[2] + t[1][3],
                t[2][0] * x[0] + t[2][1] * x[1] + t[2][2] * x[2] + t[2][3]
        };
    }

    private static double[] multiply(double[][] a, double[] x) {
        double[] out = new double[a.length];
        for (int r = 0; r < a.length; r++) {
            out[r] = a[r][0] * x[0] + a[r][1] * x[1] + a[r][2] * x[2];
        }
        return out;
    }

    private static double[] project(double[][] p, double[] x) {
        double w = p[2][0] * x[0] + p[2][1] * x[1] + p[2][2] * x[2] + p[2][3];
        double u = (p[0][0] * x[0] + p[0][1] * x[1] + p[0][2] * x[2] + p[0][3]) / w;
        double v = (p[1][0] * x[0] + p[1][1] * x[1] + p[1][2] * x[2] + p[1][3]) / w;
        return new double[]{u, v};
    }

    private static double[] projectK(double[][] k, double[][] t, double[] x) {
        double[] c = new double[]{
                t[0][0] * x[0] + t[0][1] * x[1] + t[0][2] * x[2] + t[0][3],
                t[1][0] * x[0] + t[1][1] * x[1] + t[1][2] * x[2] + t[1][3],
                t[2][0] * x[0] + t[2][1] * x[1] + t[2][2] * x[2] + t[2][3]
        };
        double w = k[2][0] * c[0] + k[2][1] * c[1] + k[2][2] * c[2];
        return new double[]{
                (k[0][0] * c[0] + k[0][1] * c[1] + k[0][2] * c[2]) / w,
                (k[1][0] * c[0] + k[1][1] * c[1] + k[1][2] * c[2]) / w
        };
    }
}
