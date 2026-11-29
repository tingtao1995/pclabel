package com.pclabel.convert;

import com.pclabel.common.BizException;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

@Component
public class XyzParser implements PointCloudParser {

    private enum Mode { XYZ, INTENSITY, RGB, INTENSITY_CLASS }

    @Override
    public String format() {
        return "xyz";
    }

    @Override
    public ParsedCloud parse(Path file) throws IOException {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(Files.newInputStream(file), StandardCharsets.US_ASCII), 1 << 20)) {
            Mode mode = null;
            boolean rgbScale = false;
            boolean builderCreated = false;
            PointCloudBuilder builder = null;
            String line;
            int lineNo = 0;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) {
                    continue;
                }
                String[] tokens = line.split("[,\\t ;]+");
                if (tokens.length < 3) {
                    throw new BizException("XYZ 第 " + lineNo + " 行字段少于 3 个");
                }
                try {
                    double x = Double.parseDouble(tokens[0]);
                    double y = Double.parseDouble(tokens[1]);
                    double z = Double.parseDouble(tokens[2]);
                    if (mode == null) {
                        mode = detectMode(tokens);
                        rgbScale = detectRgbScale(tokens, mode);
                        builder = new PointCloudBuilder(mode == Mode.RGB, mode == Mode.INTENSITY || mode == Mode.INTENSITY_CLASS, mode == Mode.INTENSITY_CLASS);
                        builderCreated = true;
                    }
                    int packed = 0;
                    if (mode == Mode.RGB) {
                        double r = Double.parseDouble(tokens[3]);
                        double g = Double.parseDouble(tokens[4]);
                        double b = Double.parseDouble(tokens[5]);
                        if (rgbScale) {
                            r *= 255;
                            g *= 255;
                            b *= 255;
                        }
                        packed = (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
                    }
                    double intensity = 0;
                    if (mode == Mode.INTENSITY) {
                        intensity = Double.parseDouble(tokens[3]);
                    } else if (mode == Mode.INTENSITY_CLASS) {
                        intensity = Double.parseDouble(tokens[3]);
                    }
                    int classValue = mode == Mode.INTENSITY_CLASS ? (int) Double.parseDouble(tokens[4]) : 0;
                    builder.add(x, y, z, packed, intensity, classValue);
                } catch (NumberFormatException e) {
                    throw new BizException("XYZ 第 " + lineNo + " 行解析失败: " + e.getMessage());
                }
            }
            if (!builderCreated) {
                throw new BizException("XYZ 文件没有有效点数据");
            }
            return builder.build();
        }
    }

    private Mode detectMode(String[] tokens) {
        if (tokens.length >= 6) {
            return Mode.RGB;
        }
        if (tokens.length == 5) {
            return Mode.INTENSITY_CLASS;
        }
        if (tokens.length >= 4) {
            return Mode.INTENSITY;
        }
        return Mode.XYZ;
    }

    private boolean detectRgbScale(String[] tokens, Mode mode) {
        if (mode != Mode.RGB) {
            return false;
        }
        try {
            double max = Math.max(Math.max(Double.parseDouble(tokens[3]), Double.parseDouble(tokens[4])),
                    Double.parseDouble(tokens[5]));
            return max <= 1.0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private int clamp(double value) {
        return Math.max(0, Math.min(255, (int) Math.round(value)));
    }
}
