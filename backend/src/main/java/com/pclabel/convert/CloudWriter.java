package com.pclabel.convert;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pclabel.common.BizException;
import com.pclabel.common.TimeUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CloudWriter {
    private static final int PREVIEW_TARGET = 1_500_000;

    private final ObjectMapper objectMapper;

    public Map<String, Object> write(ParsedCloud cloud, Path dir) throws IOException {
        if (cloud.getCount() <= 0) {
            throw new BizException("点云中没有有效点");
        }
        Files.createDirectories(dir);
        int n = cloud.getCount();
        int stride = Math.max(1, (int) Math.ceil((double) n / PREVIEW_TARGET));
        List<Map<String, Object>> levels = new ArrayList<>();
        if (stride > 1) {
            int previewCount = (n + stride - 1) / stride;
            String file = "cloud_s" + stride + ".bin";
            writeLevel(cloud, dir.resolve(file), stride);
            levels.add(level("preview", stride, previewCount, file));
        }
        writeLevel(cloud, dir.resolve("cloud.bin"), 1);
        levels.add(level("full", 1, n, "cloud.bin"));

        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("rgb", cloud.isRgb());
        attributes.put("intensity", cloud.isHasIntensity());
        attributes.put("classification", cloud.isHasClassification());
        attributes.put("intensityMin", cloud.getIntensityMin());
        attributes.put("intensityMax", cloud.getIntensityMax());

        Map<String, Object> bbox = new LinkedHashMap<>();
        bbox.put("min", cloud.getMin());
        bbox.put("max", cloud.getMax());

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("format", "pclabel-bin-v1");
        metadata.put("pointCount", n);
        metadata.put("bbox", bbox);
        metadata.put("attributes", attributes);
        metadata.put("levels", levels);
        metadata.put("createdAt", TimeUtil.now());
        objectMapper.writerWithDefaultPrettyPrinter()
                .writeValue(dir.resolve("metadata.json").toFile(), metadata);
        return metadata;
    }

    private Map<String, Object> level(String name, int stride, int count, String file) {
        Map<String, Object> level = new LinkedHashMap<>();
        level.put("name", name);
        level.put("stride", stride);
        level.put("pointCount", count);
        level.put("file", file);
        return level;
    }

    private void writeLevel(ParsedCloud cloud, Path path, int stride) throws IOException {
        int bytesPerPoint = 12
                + (cloud.isRgb() ? 3 : 0)
                + (cloud.isHasIntensity() ? 4 : 0)
                + (cloud.isHasClassification() ? 1 : 0);
        byte[] buffer = new byte[1 << 20];
        ByteBuffer bb = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN);
        int flushLimit = (buffer.length / bytesPerPoint) * bytesPerPoint;
        try (OutputStream out = new BufferedOutputStream(
                Files.newOutputStream(path, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                        StandardOpenOption.WRITE), 1 << 20)) {
            int count = cloud.getCount();
            for (int i = 0; i < count; i += stride) {
                if (bb.position() >= flushLimit) {
                    flush(out, bb);
                }
                bb.putFloat(cloud.getXs()[i]);
                bb.putFloat(cloud.getYs()[i]);
                bb.putFloat(cloud.getZs()[i]);
                if (cloud.isRgb()) {
                    bb.put(cloud.getRs()[i]);
                    bb.put(cloud.getGs()[i]);
                    bb.put(cloud.getBs()[i]);
                }
                if (cloud.isHasIntensity()) {
                    bb.putFloat(cloud.getIntensity()[i]);
                }
                if (cloud.isHasClassification()) {
                    bb.put(cloud.getClassification()[i]);
                }
            }
            if (bb.position() > 0) {
                flush(out, bb);
            }
        }
    }

    private void flush(OutputStream out, ByteBuffer bb) throws IOException {
        out.write(bb.array(), 0, bb.position());
        bb.clear();
    }
}
