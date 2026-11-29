package com.pclabel.ingest;

import java.util.List;

public record ServerImportBatchResult(String datasetId, String datasetName, List<ImportedSequence> sequences) {
}
