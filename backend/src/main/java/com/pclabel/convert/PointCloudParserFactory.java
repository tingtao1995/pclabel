package com.pclabel.convert;

import com.pclabel.common.BizException;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class PointCloudParserFactory {
    private final Map<String, PointCloudParser> parsers = new HashMap<>();

    public PointCloudParserFactory(List<PointCloudParser> parserList) {
        for (PointCloudParser parser : parserList) {
            parsers.put(parser.format().toLowerCase(Locale.ROOT), parser);
        }
    }

    public PointCloudParser resolve(String format) {
        String f = format == null ? "" : format.toLowerCase(Locale.ROOT);
        if ("laz".equals(f)) {
            throw new BizException("暂不支持 LAZ 压缩格式，请转换为 LAS/PLY/PCD 后重新上传");
        }
        if ("txt".equals(f)) {
            f = "xyz";
        }
        PointCloudParser parser = parsers.get(f);
        if (parser == null) {
            throw new BizException("不支持的点云格式: " + format);
        }
        return parser;
    }
}
