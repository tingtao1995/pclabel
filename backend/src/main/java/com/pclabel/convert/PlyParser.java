package com.pclabel.convert;

import com.pclabel.common.BizException;
import org.springframework.stereotype.Component;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class PlyParser implements PointCloudParser {

    private record Prop(String name, String type, int size) {
    }

    private record Element(String name, long count, List<Prop> props, boolean hasList) {
        int recordSize() {
            return props.stream().mapToInt(Prop::size).sum();
        }
    }

    @Override
    public String format() {
        return "ply";
    }

    @Override
    public ParsedCloud parse(Path file) throws IOException {
        try (BufferedInputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 20)) {
            List<String> lines = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            int ch;
            boolean headerDone = false;
            while ((ch = in.read()) != -1) {
                if (ch == '\n') {
                    String s = line.toString().trim();
                    line.setLength(0);
                    if (s.isEmpty()) {
                        continue;
                    }
                    lines.add(s);
                    if ("end_header".equals(s)) {
                        headerDone = true;
                        break;
                    }
                } else if (ch != '\r') {
                    line.append((char) ch);
                }
            }
            if (!headerDone || lines.isEmpty() || !lines.get(0).startsWith("ply")) {
                throw new BizException("不是有效的 PLY 文件");
            }

            String format = null;
            List<Element> elements = new ArrayList<>();
            Element current = null;
            for (String s : lines) {
                String[] parts = s.split("\\s+");
                if (parts[0].equals("format") && parts.length >= 2) {
                    format = parts[1].toLowerCase(Locale.ROOT);
                } else if (parts[0].equals("element") && parts.length >= 3) {
                    current = new Element(parts[1], Long.parseLong(parts[2]), new ArrayList<>(), false);
                    elements.add(current);
                } else if (parts[0].equals("property") && current != null) {
                    if (parts.length >= 2 && parts[1].equals("list")) {
                        current = new Element(current.name(), current.count(), current.props(), true);
                        elements.set(elements.size() - 1, current);
                    } else if (parts.length >= 3) {
                        current.props().add(new Prop(parts[2], parts[1], sizeOf(parts[1])));
                    }
                }
            }
            if (format == null) {
                throw new BizException("PLY 缺少 format 声明");
            }

            int vertexIndex = -1;
            for (int i = 0; i < elements.size(); i++) {
                if ("vertex".equals(elements.get(i).name())) {
                    vertexIndex = i;
                    break;
                }
            }
            if (vertexIndex < 0) {
                throw new BizException("PLY 缺少 vertex 元素");
            }
            Element vertex = elements.get(vertexIndex);
            if (vertex.props().isEmpty()) {
                throw new BizException("PLY vertex 没有属性");
            }

            int xi = indexOf(vertex.props(), "x");
            int yi = indexOf(vertex.props(), "y");
            int zi = indexOf(vertex.props(), "z");
            if (xi < 0 || yi < 0 || zi < 0) {
                throw new BizException("PLY 缺少 x/y/z 属性");
            }
            int ri = indexOfAny(vertex.props(), "red", "r", "diffuse_red");
            int gi = indexOfAny(vertex.props(), "green", "g", "diffuse_green");
            int bi = indexOfAny(vertex.props(), "blue", "b", "diffuse_blue");
            boolean rgb = ri >= 0 && gi >= 0 && bi >= 0;
            int ii = indexOfAny(vertex.props(), "intensity", "scalar_intensity", "reflectance");
            int ci = indexOfAny(vertex.props(), "classification", "class", "label", "scalar_class", "scalar_label");
            boolean hasIntensity = ii >= 0;
            boolean hasClass = ci >= 0;

            PointCloudBuilder builder = new PointCloudBuilder(rgb, hasIntensity, hasClass);
            boolean ascii = "ascii".equals(format);
            boolean little = !"binary_big_endian".equals(format);
            if (!ascii && !"binary_little_endian".equals(format) && !"binary_big_endian".equals(format)) {
                throw new BizException("不支持的 PLY 格式: " + format);
            }

            if (ascii) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.US_ASCII));
                long skipRecords = 0;
                for (int i = 0; i < vertexIndex; i++) {
                    skipRecords += elements.get(i).count();
                    if (elements.get(i).hasList()) {
                        // ASCII list records still occupy one line each; fine to skip lines.
                    }
                }
                for (long i = 0; i < skipRecords; i++) {
                    if (reader.readLine() == null) {
                        throw new BizException("PLY 数据不完整");
                    }
                }
                String l;
                long parsed = 0;
                while (parsed < vertex.count() && (l = reader.readLine()) != null) {
                    l = l.trim();
                    if (l.isEmpty()) {
                        continue;
                    }
                    String[] tokens = l.split("\\s+");
                    if (tokens.length < vertex.props().size()) {
                        throw new BizException("PLY ASCII 数据行字段不足");
                    }
                    try {
                        double x = Double.parseDouble(tokens[xi]);
                        double y = Double.parseDouble(tokens[yi]);
                        double z = Double.parseDouble(tokens[zi]);
                        int packed = 0;
                        if (rgb) {
                            packed = (toColor(Double.parseDouble(tokens[ri]), vertex.props().get(ri).type()) << 16)
                                    | (toColor(Double.parseDouble(tokens[gi]), vertex.props().get(gi).type()) << 8)
                                    | toColor(Double.parseDouble(tokens[bi]), vertex.props().get(bi).type());
                        }
                        double intensity = hasIntensity ? Double.parseDouble(tokens[ii]) : 0;
                        int classValue = hasClass ? (int) Double.parseDouble(tokens[ci]) : 0;
                        builder.add(x, y, z, packed, intensity, classValue);
                        parsed++;
                    } catch (NumberFormatException e) {
                        throw new BizException("PLY ASCII 数据解析失败: " + e.getMessage());
                    }
                }
            } else {
                long skipBytes = 0;
                for (int i = 0; i < vertexIndex; i++) {
                    Element e = elements.get(i);
                    if (e.hasList()) {
                        throw new BizException("不支持 vertex 之前包含列表属性的 PLY 布局");
                    }
                    skipBytes += e.count() * e.recordSize();
                }
                if (skipBytes > 0) {
                    in.skipNBytes(skipBytes);
                }
                int recordSize = vertex.recordSize();
                int[] offsets = new int[vertex.props().size()];
                int off = 0;
                for (int i = 0; i < vertex.props().size(); i++) {
                    offsets[i] = off;
                    off += vertex.props().get(i).size();
                }
                ByteOrder order = little ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN;
                try (RecordReader reader = new RecordReader(in, recordSize, order)) {
                    long parsed = 0;
                    while (parsed < vertex.count() && reader.next()) {
                        ByteBuffer bb = reader.view();
                        double x = readValue(bb, offsets[xi], vertex.props().get(xi));
                        double y = readValue(bb, offsets[yi], vertex.props().get(yi));
                        double z = readValue(bb, offsets[zi], vertex.props().get(zi));
                        int packed = 0;
                        if (rgb) {
                            packed = (toColor(readValue(bb, offsets[ri], vertex.props().get(ri)), vertex.props().get(ri).type()) << 16)
                                    | (toColor(readValue(bb, offsets[gi], vertex.props().get(gi)), vertex.props().get(gi).type()) << 8)
                                    | toColor(readValue(bb, offsets[bi], vertex.props().get(bi)), vertex.props().get(bi).type());
                        }
                        double intensity = hasIntensity ? readValue(bb, offsets[ii], vertex.props().get(ii)) : 0;
                        int classValue = hasClass ? (int) readValue(bb, offsets[ci], vertex.props().get(ci)) : 0;
                        builder.add(x, y, z, packed, intensity, classValue);
                        parsed++;
                    }
                }
            }
            return builder.build();
        }
    }

    private static int sizeOf(String type) {
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "char", "int8", "uchar", "uint8" -> 1;
            case "short", "int16", "ushort", "uint16" -> 2;
            case "int", "int32", "uint", "uint32", "float", "float32" -> 4;
            case "double", "float64" -> 8;
            default -> throw new BizException("不支持的 PLY 属性类型: " + type);
        };
    }

    private static double readValue(ByteBuffer bb, int offset, Prop prop) {
        return switch (prop.type().toLowerCase(Locale.ROOT)) {
            case "char", "int8" -> bb.get(offset);
            case "uchar", "uint8" -> bb.get(offset) & 0xFF;
            case "short", "int16" -> bb.getShort(offset);
            case "ushort", "uint16" -> bb.getShort(offset) & 0xFFFF;
            case "int", "int32" -> bb.getInt(offset);
            case "uint", "uint32" -> bb.getInt(offset) & 0xFFFFFFFFL;
            case "float", "float32" -> bb.getFloat(offset);
            case "double", "float64" -> bb.getDouble(offset);
            default -> throw new BizException("不支持的 PLY 属性类型: " + prop.type());
        };
    }

    private static int toColor(double value, String type) {
        String t = type.toLowerCase(Locale.ROOT);
        double scaled;
        if (t.contains("float") || t.contains("double")) {
            scaled = value <= 1.0 ? value * 255.0 : value;
        } else if (t.contains("ushort") || t.contains("uint16")) {
            scaled = value / 257.0;
        } else {
            scaled = value;
        }
        return Math.max(0, Math.min(255, (int) Math.round(scaled)));
    }

    private static int indexOf(List<Prop> props, String name) {
        for (int i = 0; i < props.size(); i++) {
            if (props.get(i).name().equalsIgnoreCase(name)) {
                return i;
            }
        }
        return -1;
    }

    private static int indexOfAny(List<Prop> props, String... names) {
        for (String name : names) {
            int idx = indexOf(props, name);
            if (idx >= 0) {
                return idx;
            }
        }
        return -1;
    }
}
