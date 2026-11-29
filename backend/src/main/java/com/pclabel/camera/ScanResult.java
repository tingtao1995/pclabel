package com.pclabel.camera;

import java.util.List;

public record ScanResult(List<String> cameras, int imported, int updated, int skipped, List<String> errors) {
}
