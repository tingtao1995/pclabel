package com.pclabel.export;

import com.pclabel.job.AsyncJob;

public record ExportStart(AsyncJob job, ExportSpec spec) {
}
