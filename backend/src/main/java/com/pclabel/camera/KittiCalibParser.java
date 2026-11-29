package com.pclabel.camera;

import com.pclabel.common.BizException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses KITTI calib.txt into 3x3 intrinsics and a rigid 4x4 LiDAR->camera transform.
 * The projection translation column of P is folded into the extrinsic translation so that
 * K * (R * X + t) equals P * R0_rect * Tr_velo_to_cam * X exactly.
 */
public final class KittiCalibParser {

    public record ParsedCamera(String name, double[][] intrinsics, double[][] extrinsics) {
    }

    private record Rigid(double[][] rotation, double[] translation) {
    }

    private KittiCalibParser() {
    }

    /**
     * Parses a single-camera calibration file (e.g. calib/CAM_FRONT.txt) that stores one
     * "P:" projection matrix and one "Tr_velo_to_cam:" rigid transform.
     */
    public static ParsedCamera parseCamera(String text, String name) {
        Map<String, double[]> values = readValues(text);
        double[] p = first(values, "P", "P0", "P_rect_0", "P_rect_00");
        if (p == null) {
            throw new BizException("未找到 P 投影矩阵，无法解析相机标定");
        }
        return build(name, p, rigid(values));
    }

    public static List<ParsedCamera> parse(String text) {
        Map<String, double[]> values = readValues(text);
        Rigid rigid = rigid(values);

        List<ParsedCamera> cameras = new ArrayList<>();
        for (int index = 0; index < 4; index++) {
            double[] p = first(values, "P" + index, "P_rect_0" + index);
            if (p == null) {
                continue;
            }
            cameras.add(build("image_" + index, p, rigid));
        }
        if (cameras.isEmpty()) {
            throw new BizException("未找到 P0-P3 投影矩阵，无法导入 KITTI 标定");
        }
        cameras.sort(Comparator.comparing(ParsedCamera::name));
        return cameras;
    }

    private static Map<String, double[]> readValues(String text) {
        if (text == null || text.isBlank()) {
            throw new BizException("标定内容为空");
        }
        Map<String, double[]> values = new LinkedHashMap<>();
        for (String rawLine : text.split("\\R")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int colon = line.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String key = line.substring(0, colon).trim();
            String[] tokens = line.substring(colon + 1).trim().split("\\s+");
            List<Double> numbers = new ArrayList<>();
            boolean valid = true;
            for (String token : tokens) {
                if (token.isEmpty()) {
                    continue;
                }
                try {
                    double value = Double.parseDouble(token);
                    if (!Double.isFinite(value)) {
                        valid = false;
                        break;
                    }
                    numbers.add(value);
                } catch (NumberFormatException e) {
                    valid = false;
                    break;
                }
            }
            if (valid && !numbers.isEmpty()) {
                values.put(key, numbers.stream().mapToDouble(Double::doubleValue).toArray());
            }
        }
        return values;
    }

    private static Rigid rigid(Map<String, double[]> values) {
        double[][] r0 = identity(3);
        double[] r0Values = first(values, "R0_rect", "R_rect");
        if (r0Values != null) {
            if (r0Values.length < 9) {
                throw new BizException("R0_rect 需要 9 个数值");
            }
            r0 = reshape(r0Values, 3, 3, "R0_rect");
        }

        double[][] trRotation = identity(3);
        double[] trTranslation = new double[3];
        double[] rot = first(values, "Tr_velo_to_cam_rot", "Tr_velo_cam_rot");
        double[] trans = first(values, "Tr_velo_to_cam_trans", "Tr_velo_cam_trans");
        if (rot != null || trans != null) {
            if (rot == null || rot.length < 9) {
                throw new BizException("Tr_velo_to_cam_rot 需要 9 个数值");
            }
            if (trans == null || trans.length < 3) {
                throw new BizException("Tr_velo_to_cam_trans 需要 3 个数值");
            }
            trRotation = reshape(rot, 3, 3, "Tr_velo_to_cam_rot");
            trTranslation = new double[]{trans[0], trans[1], trans[2]};
        } else {
            double[] tr = first(values, "Tr_velo_to_cam", "Tr_velo_cam");
            if (tr != null) {
                if (tr.length < 12) {
                    throw new BizException("Tr_velo_to_cam 需要 12 个数值");
                }
                trRotation = new double[][]{
                        {tr[0], tr[1], tr[2]},
                        {tr[4], tr[5], tr[6]},
                        {tr[8], tr[9], tr[10]}
                };
                trTranslation = new double[]{tr[3], tr[7], tr[11]};
            }
        }

        return new Rigid(multiply(r0, trRotation), multiply(r0, trTranslation));
    }

    private static ParsedCamera build(String name, double[] p, Rigid rigid) {
        if (p.length < 12) {
            throw new BizException("投影矩阵需要 12 个数值");
        }
        double[][] projection = reshape(p, 3, 4, "P");
        double[][] intrinsics = new double[][]{
                {projection[0][0], projection[0][1], projection[0][2]},
                {projection[1][0], projection[1][1], projection[1][2]},
                {projection[2][0], projection[2][1], projection[2][2]}
        };
        double[][] inverse = invert(intrinsics);
        double[] p4 = new double[]{projection[0][3], projection[1][3], projection[2][3]};
        double[] offset = multiply(inverse, p4);
        double[][] rotation = rigid.rotation();
        double[] translation = rigid.translation();
        double[][] extrinsics = new double[][]{
                {rotation[0][0], rotation[0][1], rotation[0][2], translation[0] + offset[0]},
                {rotation[1][0], rotation[1][1], rotation[1][2], translation[1] + offset[1]},
                {rotation[2][0], rotation[2][1], rotation[2][2], translation[2] + offset[2]},
                {0, 0, 0, 1}
        };
        return new ParsedCamera(name, intrinsics, extrinsics);
    }

    private static double[] first(Map<String, double[]> values, String... keys) {
        for (String key : keys) {
            if (values.containsKey(key)) {
                return values.get(key);
            }
            for (Map.Entry<String, double[]> entry : values.entrySet()) {
                if (entry.getKey().toLowerCase(Locale.ROOT).equals(key.toLowerCase(Locale.ROOT))) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    private static double[][] reshape(double[] values, int rows, int cols, String name) {
        double[][] matrix = new double[rows][cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                matrix[r][c] = values[r * cols + c];
            }
        }
        return matrix;
    }

    private static double[][] identity(int size) {
        double[][] matrix = new double[size][size];
        for (int i = 0; i < size; i++) {
            matrix[i][i] = 1;
        }
        return matrix;
    }

    private static double[][] multiply(double[][] a, double[][] b) {
        int rows = a.length;
        int cols = b[0].length;
        double[][] result = new double[rows][cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                double sum = 0;
                for (int k = 0; k < b.length; k++) {
                    sum += a[r][k] * b[k][c];
                }
                result[r][c] = sum;
            }
        }
        return result;
    }

    private static double[] multiply(double[][] a, double[] b) {
        double[] result = new double[a.length];
        for (int r = 0; r < a.length; r++) {
            double sum = 0;
            for (int c = 0; c < b.length; c++) {
                sum += a[r][c] * b[c];
            }
            result[r] = sum;
        }
        return result;
    }

    private static double[][] invert(double[][] m) {
        double det = m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1])
                - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0])
                + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]);
        if (!Double.isFinite(det) || Math.abs(det) < 1e-12) {
            throw new BizException("内参矩阵不可逆，请检查 KITTI 标定");
        }
        double[][] inv = new double[3][3];
        inv[0][0] = (m[1][1] * m[2][2] - m[1][2] * m[2][1]) / det;
        inv[0][1] = (m[0][2] * m[2][1] - m[0][1] * m[2][2]) / det;
        inv[0][2] = (m[0][1] * m[1][2] - m[0][2] * m[1][1]) / det;
        inv[1][0] = (m[1][2] * m[2][0] - m[1][0] * m[2][2]) / det;
        inv[1][1] = (m[0][0] * m[2][2] - m[0][2] * m[2][0]) / det;
        inv[1][2] = (m[0][2] * m[1][0] - m[0][0] * m[1][2]) / det;
        inv[2][0] = (m[1][0] * m[2][1] - m[1][1] * m[2][0]) / det;
        inv[2][1] = (m[0][1] * m[2][0] - m[0][0] * m[2][1]) / det;
        inv[2][2] = (m[0][0] * m[1][1] - m[0][1] * m[1][0]) / det;
        for (double[] row : inv) {
            for (double value : row) {
                if (!Double.isFinite(value)) {
                    throw new BizException("内参矩阵不可逆，请检查 KITTI 标定");
                }
            }
        }
        return inv;
    }
}
