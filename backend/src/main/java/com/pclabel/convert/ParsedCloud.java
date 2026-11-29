package com.pclabel.convert;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ParsedCloud {
    private final int count;
    private final float[] xs;
    private final float[] ys;
    private final float[] zs;
    private final byte[] rs;
    private final byte[] gs;
    private final byte[] bs;
    private final float[] intensity;
    private final byte[] classification;
    private final boolean rgb;
    private final boolean hasIntensity;
    private final boolean hasClassification;
    private final double[] min;
    private final double[] max;
    private final float intensityMin;
    private final float intensityMax;
}
