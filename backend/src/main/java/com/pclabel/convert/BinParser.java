package com.pclabel.convert;

import com.pclabel.common.BizException;
import org.springframework.stereotype.Component;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

@Component
public class BinParser implements PointCloudParser {
    @Override
    public String format() {
        return "bin";
    }

    @Override
    public ParsedCloud parse(Path file) throws IOException {
        long size = Files.size(file);
        int recordSize;
        if (size % 16 == 0) {
            recordSize = 16;
        } else if (size % 12 == 0) {
            recordSize = 12;
        } else {
            throw new BizException("BIN 文件大小不是 12 或 16 字节的整数倍");
        }
        int pointCount = (int) (size / recordSize);
        boolean hasIntensity = recordSize >= 16;
        PointCloudBuilder builder = new PointCloudBuilder(false, hasIntensity, false);
        try (BufferedInputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 20);
             RecordReader reader = new RecordReader(in, recordSize, ByteOrder.LITTLE_ENDIAN)) {
            int parsed = 0;
            while (parsed < pointCount && reader.next()) {
                var bb = reader.view();
                float x = bb.getFloat(0);
                float y = bb.getFloat(4);
                float z = bb.getFloat(8);
                float intensity = hasIntensity ? bb.getFloat(12) : 0f;
                builder.add(x, y, z, 0, intensity, 0);
                parsed++;
            }
        }
        return builder.build();
    }
}
