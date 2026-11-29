package com.pclabel.ingest;

import com.pclabel.common.R;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/datasets/{datasetId}/imports")
@RequiredArgsConstructor
public class ServerImportController {
    private final ServerImportService importService;

    @PostMapping("/server")
    public R<ServerImportBatchResult> importServer(@PathVariable String datasetId,
                                                   @Valid @RequestBody ServerImportRequest req) {
        return R.ok(importService.importSequences(datasetId, req));
    }
}
