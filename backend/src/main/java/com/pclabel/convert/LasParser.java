package com.pclabel.convert;

import com.pclabel.common.BizException;
import org.springframework.stereotype.Component;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

@Component
public class LasParser implements PointCloudParser {
    @Override
    public String format() {
        return "las";
    }

    @Override
    public ParsedCloud parse(Path file) throws IOException {
        long fileSize = Files.size(file);
        if (fileSize < 227) {
            throw new BizException("LAS 文件头不完整");
        }
        try (BufferedInputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 20)) {
            byte[] first = in.readNBytes(227);
            if (first.length < 227 || first[0] != 'L' || first[1] != 'A' || first[2] != 'S' || first[3] != 'F') {
                throw new BizException("不是有效的 LAS 文件");
            }
            ByteBuffer hb = ByteBuffer.wrap(first).order(ByteOrder.LITTLE_ENDIAN);
            int minorVersion = first[25] & 0xFF;
            long pointDataOffset = Integer.toUnsignedLong(hb.getInt(96));
            int pointFormat = first[104] & 0xFF;
            int recordLength = hb.getShort(105) & 0xFFFF;
            long legacyCount = Integer.toUnsignedLong(hb.getInt(107));
            double scaleX = hb.getDouble(131);
            double scaleY = hb.getDouble(139);
            double scaleZ = hb.getDouble(147);
            double offsetX = hb.getDouble(155);
            double offsetY = hb.getDouble(163);
            double offsetZ = hb.getDouble(171);
            if (pointDataOffset < 227) {
                throw new BizException("LAS 点数据偏移无效");
            }

            int extraLength = (int) Math.min(pointDataOffset - 227, 148);
            byte[] header = first;
            if (extraLength > 0) {
                byte[] extra = in.readNBytes(extraLength);
                header = new byte[first.length + extra.length];
                System.arraycopy(first, 0, header, 0, first.length);
                System.arraycopy(extra, 0, header, first.length, extra.length);
            }
            if (containsLaszip(header)) {
                throw new BizException("检测到 LASzip 压缩数据，请先解压为 LAS/PLY 后上传");
            }
            long consumed = header.length;
            if (pointDataOffset > consumed) {
                in.skipNBytes(pointDataOffset - consumed);
            }
            ByteBuffer all = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
            long numPoints = legacyCount;
            if (numPoints == 0 && minorVersion >= 4 && header.length >= 255) {
                numPoints = all.getLong(247);
            }
            if (numPoints <= 0) {
                throw new BizException("LAS 文件没有点数据");
            }
            if (numPoints > Integer.MAX_VALUE) {
                throw new BizException("LAS 点数超出单文件支持范围");
            }
            if (pointFormat > 10) {
                throw new BizException("不支持的 LAS 点格式: " + pointFormat);
            }

            int classOffset = pointFormat >= 6 ? 16 : 15;
            int rgbOffset = switch (pointFormat) {
                case 2 -> 20;
                case 3, 5 -> 28;
                case 7, 8, 10 -> 30;
                default -> -1;
            };
            int minRecord = Math.max(20, classOffset + 1);
            if (rgbOffset >= 0) {
                minRecord = Math.max(minRecord, rgbOffset + 6);
            }
            if (recordLength < minRecord) {
                throw new BizException("LAS 点记录长度与格式不匹配");
            }

            boolean hasRgb = rgbOffset >= 0;
            PointCloudBuilder builder = new PointCloudBuilder(hasRgb, true, true);
            try (RecordReader reader = new RecordReader(in, recordLength, ByteOrder.LITTLE_ENDIAN)) {
                long parsed = 0;
                while (parsed < numPoints && reader.next()) {
                    ByteBuffer bb = reader.view();
                    double x = bb.getInt(0) * scaleX + offsetX;
                    double y = bb.getInt(4) * scaleY + offsetY;
                    double z = bb.getInt(8) * scaleZ + offsetZ;
                    int intensity = bb.getShort(12) & 0xFFFF;
                    int classification = bb.get(classOffset) & 0xFF;
                    int packed = 0;
                    if (hasRgb) {
                        int r = ((bb.getShort(rgbOffset) & 0xFFFF) >> 8);
                        int g = ((bb.getShort(rgbOffset + 2) & 0xFFFF) >> 8);
                        int b = ((bb.getShort(rgbOffset + 4) & 0xFFFF) >> 8);
                        packed = (r << 16) | (g << 8) | b;
                    }
                    builder.add(x, y, z, packed, intensity, classification);
                    parsed++;
                }
            }
            return builder.build();
        }
    }

    private boolean containsLaszip(byte[] header) {
        int start = 227;
        int end = Math.min(header.length, 400);
        if (end <= start) {
            return false;
        }
        String tail = new String(header, start, end - start, StandardCharsets.ISO_8859_1)
                .toLowerCase(Locale.ROOT);
        return tail.contains("laszip");
    }
}
