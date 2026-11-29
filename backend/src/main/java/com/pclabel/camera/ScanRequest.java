package com.pclabel.camera;

public record ScanRequest(String directory, String cameraName, Boolean overwrite) {
}
