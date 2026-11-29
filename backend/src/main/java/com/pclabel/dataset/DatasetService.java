package com.pclabel.dataset;

import com.pclabel.audit.AuditService;
import com.pclabel.common.BizException;
import com.pclabel.project.ProjectAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DatasetService {
    private final DatasetMapper datasetMapper;
    private final DatasetPurgeService purgeService;
    private final ProjectAccess access;
    private final AuditService auditService;

    public List<DatasetVo> list(String projectId) {
        access.requireMember(projectId);
        return datasetMapper.listByProject(projectId);
    }

    public Dataset get(String datasetId) {
        Dataset dataset = datasetMapper.selectById(datasetId);
        if (dataset == null || Boolean.TRUE.equals(dataset.getDeleted())) {
            throw BizException.notFound("数据集");
        }
        access.requireMember(dataset.getProjectId());
        return dataset;
    }

    public Dataset requireManager(String datasetId) {
        Dataset dataset = get(datasetId);
        access.requireManager(dataset.getProjectId());
        return dataset;
    }

    public DatasetVo create(String projectId, DatasetRequest req) {
        access.requireManager(projectId);
        String type = StringUtils.hasText(req.type()) ? req.type().trim().toUpperCase() : "SINGLE_FRAME";
        if (!type.equals("SINGLE_FRAME") && !type.equals("SEQUENCE")) {
            throw new BizException("数据集类型只能为 SINGLE_FRAME 或 SEQUENCE");
        }
        Dataset dataset = new Dataset();
        dataset.setProjectId(projectId);
        dataset.setName(req.name().trim());
        dataset.setType(type);
        dataset.setDescription(req.description());
        dataset.setDeleted(false);
        datasetMapper.insert(dataset);
        auditService.log("CREATE", "DATASET", dataset.getId(), Map.of("name", dataset.getName()));
        return toVo(dataset);
    }

    public DatasetVo update(String datasetId, DatasetRequest req) {
        Dataset dataset = requireManager(datasetId);
        if (StringUtils.hasText(req.name())) {
            dataset.setName(req.name().trim());
        }
        if (req.description() != null) {
            dataset.setDescription(req.description());
        }
        datasetMapper.updateById(dataset);
        auditService.log("UPDATE", "DATASET", datasetId, null);
        return toVo(dataset);
    }

    @Transactional
    public void delete(String datasetId) {
        Dataset dataset = requireManager(datasetId);
        purgeService.deleteDatasetContent(dataset);
        auditService.log("DELETE", "DATASET", datasetId, Map.of("name", dataset.getName()));
    }

    private DatasetVo toVo(Dataset dataset) {
        return new DatasetVo(dataset.getId(), dataset.getProjectId(), dataset.getName(),
                dataset.getType(), dataset.getDescription(), dataset.getCreatedAt(),
                datasetMapper.countFiles(dataset.getId()),
                datasetMapper.countSequences(dataset.getId()));
    }
}
