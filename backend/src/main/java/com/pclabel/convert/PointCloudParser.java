package com.pclabel.convert;

import java.io.IOException;
import java.nio.file.Path;

public interface PointCloudParser {
    String format();

    ParsedCloud parse(Path file) throws IOException;
}
