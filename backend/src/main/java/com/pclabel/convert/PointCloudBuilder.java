package com.pclabel.convert;

import java.util.Arrays;

public class PointCloudBuilder {
    private final boolean rgb;
    private final boolean hasIntensity;
    private final boolean hasClassification;

    private float[] xs = new float[8192];
    private float[] ys = new float[8192];
    private float[] zs = new float[8192];
    private byte[] rs;
    private byte[] gs;
    private byte[] bs;
    private float[] intensity;
    private byte[] classification;

    private int size;
    private double minX = Double.MAX_VALUE;
    private double minY = Double.MAX_VALUE;
    private double minZ = Double.MAX_VALUE;
    private double maxX = -Double.MAX_VALUE;
    private double maxY = -Double.MAX_VALUE;
    private double maxZ = -Double.MAX_VALUE;
    private float intensityMin = Float.MAX_VALUE;
    private float intensityMax = -Float.MAX_VALUE;

    public PointCloudBuilder(boolean rgb, boolean hasIntensity, boolean hasClassification) {
        this.rgb = rgb;
        this.hasIntensity = hasIntensity;
        this.hasClassification = hasClassification;
        if (rgb) {
            rs = new byte[8192];
            gs = new byte[8192];
            bs = new byte[8192];
        }
        if (hasIntensity) {
            intensity = new float[8192];
        }
        if (hasClassification) {
            classification = new byte[8192];
        }
    }

    public void add(double x, double y, double z, int packedRgb, double intensityValue, int classValue) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return;
        }
        if (size == xs.length) {
            int next = Math.max(size + 1, size + (size >> 1));
            xs = Arrays.copyOf(xs, next);
            ys = Arrays.copyOf(ys, next);
            zs = Arrays.copyOf(zs, next);
            if (rgb) {
                rs = Arrays.copyOf(rs, next);
                gs = Arrays.copyOf(gs, next);
                bs = Arrays.copyOf(bs, next);
            }
            if (hasIntensity) {
                intensity = Arrays.copyOf(intensity, next);
            }
            if (hasClassification) {
                classification = Arrays.copyOf(classification, next);
            }
        }
        xs[size] = (float) x;
        ys[size] = (float) y;
        zs[size] = (float) z;
        if (rgb) {
            rs[size] = (byte) ((packedRgb >> 16) & 0xFF);
            gs[size] = (byte) ((packedRgb >> 8) & 0xFF);
            bs[size] = (byte) (packedRgb & 0xFF);
        }
        if (hasIntensity) {
            float v = Float.isFinite((float) intensityValue) ? (float) intensityValue : 0f;
            intensity[size] = v;
            if (v < intensityMin) intensityMin = v;
            if (v > intensityMax) intensityMax = v;
        }
        if (hasClassification) {
            classification[size] = (byte) (classValue & 0xFF);
        }
        if (x < minX) minX = x;
        if (y < minY) minY = y;
        if (z < minZ) minZ = z;
        if (x > maxX) maxX = x;
        if (y > maxY) maxY = y;
        if (z > maxZ) maxZ = z;
        size++;
    }

    public int size() {
        return size;
    }

    public ParsedCloud build() {
        double[] min = new double[]{minX, minY, minZ};
        double[] max = new double[]{maxX, maxY, maxZ};
        if (size == 0) {
            min = new double[]{0, 0, 0};
            max = new double[]{0, 0, 0};
        }
        float iMin = hasIntensity && intensityMin != Float.MAX_VALUE ? intensityMin : 0f;
        float iMax = hasIntensity && intensityMax != -Float.MAX_VALUE ? intensityMax : 1f;
        return new ParsedCloud(size,
                Arrays.copyOf(xs, size), Arrays.copyOf(ys, size), Arrays.copyOf(zs, size),
                rgb ? Arrays.copyOf(rs, size) : null,
                rgb ? Arrays.copyOf(gs, size) : null,
                rgb ? Arrays.copyOf(bs, size) : null,
                hasIntensity ? Arrays.copyOf(intensity, size) : null,
                hasClassification ? Arrays.copyOf(classification, size) : null,
                rgb, hasIntensity, hasClassification, min, max, iMin, iMax);
    }
}
