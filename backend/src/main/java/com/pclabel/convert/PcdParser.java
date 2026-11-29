package com.pclabel.convert;

import com.pclabel.common.BizException;
import org.springframework.stereotype.Component;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class PcdParser implements PointCloudParser {

    private record Field(String name, char type, int size, int count, int offset) {
    }

    @Override
    public String format() {
        return "pcd";
    }

    @Override
    public ParsedCloud parse(Path file) throws IOException {
        try (BufferedInputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 20)) {
            Map<String, String> header = new LinkedHashMap<>();
            String dataMode = null;
            StringBuilder line = new StringBuilder();
            int ch;
            while ((ch = in.read()) != -1) {
                if (ch == '\n') {
                    String s = line.toString().trim();
                    line.setLength(0);
                    if (s.isEmpty() || s.startsWith("#")) {
                        continue;
                    }
                    int sp = s.indexOf(' ');
                    String key = (sp < 0 ? s : s.substring(0, sp)).toUpperCase(Locale.ROOT);
                    String value = sp < 0 ? "" : s.substring(sp + 1).trim();
                    header.put(key, value);
                    if ("DATA".equals(key)) {
                        dataMode = value.toLowerCase(Locale.ROOT);
                        break;
                    }
                } else if (ch != '\r') {
                    line.append((char) ch);
                }
            }
            if (dataMode == null) {
                throw new BizException("PCD 文件头缺少 DATA 行");
            }

            List<String> names = split(header.get("FIELDS"));
            List<String> sizes = split(header.get("SIZE"));
            List<String> types = split(header.get("TYPE"));
            List<String> counts = split(header.getOrDefault("COUNT", ""));
            if (names.isEmpty() || names.size() != sizes.size() || names.size() != types.size()) {
                throw new BizException("PCD 文件头字段定义不完整");
            }
            int pointCount;
            try {
                pointCount = header.containsKey("POINTS") ? Integer.parseInt(header.get("POINTS"))
                        : Integer.parseInt(header.getOrDefault("WIDTH", "0"))
                        * Integer.parseInt(header.getOrDefault("HEIGHT", "1"));
            } catch (NumberFormatException e) {
                throw new BizException("PCD 点数信息无效");
            }
            if (pointCount <= 0) {
                throw new BizException("PCD 点数为 0");
            }

            List<Field> fields = new ArrayList<>();
            int offset = 0;
            for (int i = 0; i < names.size(); i++) {
                String name = names.get(i).toLowerCase(Locale.ROOT);
                int size = Integer.parseInt(sizes.get(i));
                int count = counts.size() > i ? Integer.parseInt(counts.get(i)) : 1;
                char type = types.get(i).toUpperCase(Locale.ROOT).charAt(0);
                fields.add(new Field(name, type, size, count, offset));
                offset += size * count;
            }
            int recordSize = offset;
            int slotTotal = fields.stream().mapToInt(f -> f.count()).sum();

            int xi = indexOf(fields, "x");
            int yi = indexOf(fields, "y");
            int zi = indexOf(fields, "z");
            if (xi < 0 || yi < 0 || zi < 0) {
                throw new BizException("PCD 缺少 x/y/z 字段");
            }
            int rgbPacked = indexOfAny(fields, "rgb", "rgba", "color");
            int ri = indexOf(fields, "r");
            int gi = indexOf(fields, "g");
            int bi = indexOf(fields, "b");
            boolean separateRgb = rgbPacked < 0 && ri >= 0 && gi >= 0 && bi >= 0;
            int ii = indexOfAny(fields, "intensity", "reflectance", "i");
            int ci = indexOfAny(fields, "class", "label", "classification", "cls", "semantic");

            boolean rgb = rgbPacked >= 0 || separateRgb;
            boolean hasIntensity = ii >= 0;
            boolean hasClass = ci >= 0;

            int[] slotStart = new int[fields.size()];
            int running = 0;
            for (int i = 0; i < fields.size(); i++) {
                slotStart[i] = running;
                running += fields.get(i).count();
            }

            PointCloudBuilder builder = new PointCloudBuilder(rgb, hasIntensity, hasClass);

            switch (dataMode) {
                case "ascii" -> parseAscii(in, pointCount, slotTotal, fields, slotStart, xi, yi, zi,
                        rgbPacked, ri, gi, bi, ii, ci, builder);
                case "binary" -> parseBinary(in, pointCount, recordSize, xi, yi, zi,
                        rgbPacked, ri, gi, bi, ii, ci, fields, builder);
                case "binary_compressed" -> parseCompressed(in, pointCount, xi, yi, zi,
                        rgbPacked, ri, gi, bi, ii, ci, fields, builder);
                default -> throw new BizException("不支持的 PCD 数据模式: " + dataMode);
            }
            return builder.build();
        }
    }

    private void parseAscii(BufferedInputStream in, int pointCount, int slotTotal, List<Field> fields,
                            int[] slotStart, int xi, int yi, int zi, int rgbPacked, int ri, int gi, int bi,
                            int ii, int ci, PointCloudBuilder builder) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.US_ASCII));
        String line;
        int parsed = 0;
        while (parsed < pointCount && (line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] tokens = line.split("\\s+");
            if (tokens.length < slotTotal) {
                throw new BizException("PCD ASCII 数据行字段不足");
            }
            try {
                double x = Double.parseDouble(tokens[slotStart[xi]]);
                double y = Double.parseDouble(tokens[slotStart[yi]]);
                double z = Double.parseDouble(tokens[slotStart[zi]]);
                int packed = 0;
                if (rgbPacked >= 0) {
                    packed = (int) (long) Double.parseDouble(tokens[slotStart[rgbPacked]]);
                } else if (ri >= 0 && gi >= 0 && bi >= 0) {
                    packed = (clampColor((int) Double.parseDouble(tokens[slotStart[ri]])) << 16)
                            | (clampColor((int) Double.parseDouble(tokens[slotStart[gi]])) << 8)
                            | clampColor((int) Double.parseDouble(tokens[slotStart[bi]]));
                }
                double intensity = ii >= 0 ? Double.parseDouble(tokens[slotStart[ii]]) : 0;
                int classValue = ci >= 0 ? (int) Double.parseDouble(tokens[slotStart[ci]]) : 0;
                builder.add(x, y, z, packed, intensity, classValue);
                parsed++;
            } catch (NumberFormatException e) {
                throw new BizException("PCD ASCII 数据解析失败: " + e.getMessage());
            }
        }
    }

    private void parseBinary(BufferedInputStream in, int pointCount, int recordSize, int xi, int yi, int zi,
                             int rgbPacked, int ri, int gi, int bi, int ii, int ci, List<Field> fields,
                             PointCloudBuilder builder) throws IOException {
        try (RecordReader reader = new RecordReader(in, recordSize, ByteOrder.LITTLE_ENDIAN)) {
            int parsed = 0;
            while (parsed < pointCount && reader.next()) {
                ByteBuffer bb = reader.view();
                double x = readValue(bb, fields.get(xi), 0);
                double y = readValue(bb, fields.get(yi), 0);
                double z = readValue(bb, fields.get(zi), 0);
                int packed = 0;
                if (rgbPacked >= 0) {
                    packed = readPacked(bb, fields.get(rgbPacked));
                } else if (ri >= 0 && gi >= 0 && bi >= 0) {
                    packed = (clampColor((int) readValue(bb, fields.get(ri), 0)) << 16)
                            | (clampColor((int) readValue(bb, fields.get(gi), 0)) << 8)
                            | clampColor((int) readValue(bb, fields.get(bi), 0));
                }
                double intensity = ii >= 0 ? readValue(bb, fields.get(ii), 0) : 0;
                int classValue = ci >= 0 ? (int) readValue(bb, fields.get(ci), 0) : 0;
                builder.add(x, y, z, packed, intensity, classValue);
                parsed++;
            }
        }
    }

    private void parseCompressed(BufferedInputStream in, int pointCount, int xi, int yi, int zi,
                                 int rgbPacked, int ri, int gi, int bi, int ii, int ci,
                                 List<Field> fields, PointCloudBuilder builder) throws IOException {
        byte[] sizeBytes = in.readNBytes(8);
        if (sizeBytes.length < 8) {
            throw new BizException("PCD 压缩数据头不完整");
        }
        ByteBuffer sizes = ByteBuffer.wrap(sizeBytes).order(ByteOrder.LITTLE_ENDIAN);
        int compressedSize = sizes.getInt();
        int uncompressedSize = sizes.getInt();
        byte[] compressed = in.readNBytes(compressedSize);
        if (compressed.length < compressedSize) {
            throw new BizException("PCD 压缩数据不完整");
        }
        byte[] raw;
        try {
            raw = Lzf.decompress(compressed, uncompressedSize);
        } catch (RuntimeException e) {
            throw new BizException("PCD 压缩数据解压失败");
        }
        ByteBuffer bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        int[] fieldBase = new int[fields.size()];
        int base = 0;
        for (int i = 0; i < fields.size(); i++) {
            Field f = fields.get(i);
            fieldBase[i] = base;
            base += f.size() * f.count() * pointCount;
        }
        for (int p = 0; p < pointCount; p++) {
            int xOff = fieldBase[xi] + p * fields.get(xi).size() * fields.get(xi).count();
            int yOff = fieldBase[yi] + p * fields.get(yi).size() * fields.get(yi).count();
            int zOff = fieldBase[zi] + p * fields.get(zi).size() * fields.get(zi).count();
            double x = readValue(bb, fields.get(xi), xOff);
            double y = readValue(bb, fields.get(yi), yOff);
            double z = readValue(bb, fields.get(zi), zOff);
            int packed = 0;
            if (rgbPacked >= 0) {
                int off = fieldBase[rgbPacked] + p * fields.get(rgbPacked).size() * fields.get(rgbPacked).count();
                packed = readPackedAt(bb, fields.get(rgbPacked), off);
            } else if (ri >= 0 && gi >= 0 && bi >= 0) {
                int rOff = fieldBase[ri] + p * fields.get(ri).size() * fields.get(ri).count();
                int gOff = fieldBase[gi] + p * fields.get(gi).size() * fields.get(gi).count();
                int bOff = fieldBase[bi] + p * fields.get(bi).size() * fields.get(bi).count();
                packed = (clampColor((int) readValue(bb, fields.get(ri), rOff)) << 16)
                        | (clampColor((int) readValue(bb, fields.get(gi), gOff)) << 8)
                        | clampColor((int) readValue(bb, fields.get(bi), bOff));
            }
            double intensity = 0;
            if (ii >= 0) {
                int off = fieldBase[ii] + p * fields.get(ii).size() * fields.get(ii).count();
                intensity = readValue(bb, fields.get(ii), off);
            }
            int classValue = 0;
            if (ci >= 0) {
                int off = fieldBase[ci] + p * fields.get(ci).size() * fields.get(ci).count();
                classValue = (int) readValue(bb, fields.get(ci), off);
            }
            builder.add(x, y, z, packed, intensity, classValue);
        }
    }

    private static int readPacked(ByteBuffer bb, Field f) {
        int off = f.offset();
        return switch (f.size()) {
            case 1 -> bb.get(off) & 0xFF;
            case 2 -> bb.getShort(off) & 0xFFFF;
            case 4 -> bb.getInt(off);
            default -> (int) bb.getLong(off);
        };
    }

    private static int readPackedAt(ByteBuffer bb, Field f, int off) {
        return switch (f.size()) {
            case 1 -> bb.get(off) & 0xFF;
            case 2 -> bb.getShort(off) & 0xFFFF;
            case 4 -> bb.getInt(off);
            default -> (int) bb.getLong(off);
        };
    }

    private static double readValue(ByteBuffer bb, Field f, int extraOffset) {
        int off = f.offset() + extraOffset;
        try {
            return switch (f.type()) {
                case 'F' -> switch (f.size()) {
                    case 4 -> bb.getFloat(off);
                    case 8 -> bb.getDouble(off);
                    default -> throw new BizException("不支持的浮点字段大小: " + f.size());
                };
                case 'U' -> switch (f.size()) {
                    case 1 -> bb.get(off) & 0xFF;
                    case 2 -> bb.getShort(off) & 0xFFFF;
                    case 4 -> bb.getInt(off) & 0xFFFFFFFFL;
                    case 8 -> bb.getLong(off);
                    default -> throw new BizException("不支持的整型字段大小: " + f.size());
                };
                case 'I' -> switch (f.size()) {
                    case 1 -> bb.get(off);
                    case 2 -> bb.getShort(off);
                    case 4 -> bb.getInt(off);
                    case 8 -> bb.getLong(off);
                    default -> throw new BizException("不支持的整型字段大小: " + f.size());
                };
                default -> throw new BizException("不支持的 PCD 字段类型: " + f.type());
            };
        } catch (IndexOutOfBoundsException e) {
            throw new BizException("PCD 数据越界，文件可能已损坏");
        }
    }

    private static int indexOf(List<Field> fields, String name) {
        for (int i = 0; i < fields.size(); i++) {
            if (fields.get(i).name().equals(name)) {
                return i;
            }
        }
        return -1;
    }

    private static int indexOfAny(List<Field> fields, String... names) {
        for (String name : names) {
            int idx = indexOf(fields, name);
            if (idx >= 0) {
                return idx;
            }
        }
        return -1;
    }

    private static int clampColor(int value) {
        return Math.max(0, Math.min(255, value));
    }

    private static List<String> split(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return List.of(value.trim().split("\\s+"));
    }
}
