package com.pclabel.dataset;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
public class SequenceService {
    private final SequenceMapper sequenceMapper;
    private final DatasetMapper datasetMapper;
    private final DatasetPurgeService purgeService;
    private final ProjectAccess access;
    private final AuditService auditService;

    public SequenceContext requireSequence(String sequenceId) {
        Sequence sequence = sequenceMapper.selectById(sequenceId);
        if (sequence == null) {
            throw BizException.notFound("序列");
        }
        Dataset dataset = datasetMapper.selectById(sequence.getDatasetId());
        if (dataset == null || Boolean.TRUE.equals(dataset.getDeleted())) {
            throw BizException.notFound("序列");
        }
        access.requireMember(dataset.getProjectId());
        return new SequenceContext(sequence, dataset);
    }

    public SequenceContext requireSequenceManager(String sequenceId) {
        SequenceContext ctx = requireSequence(sequenceId);
        access.requireManager(ctx.projectId());
        return ctx;
    }

    public List<SequenceVo> listByDataset(String datasetId) {
        Dataset dataset = datasetMapper.selectById(datasetId);
        if (dataset == null || Boolean.TRUE.equals(dataset.getDeleted())) {
            throw BizException.notFound("数据集");
        }
        access.requireMember(dataset.getProjectId());
        return sequenceMapper.listByDataset(datasetId);
    }

    public List<SequenceVo> listByProject(String projectId) {
        access.requireMember(projectId);
        return sequenceMapper.listByProject(projectId);
    }

    public SequenceVo get(String sequenceId) {
        requireSequence(sequenceId);
        return sequenceMapper.findVo(sequenceId);
    }

    public SequenceVo create(String datasetId, SequenceRequest req) {
        Dataset dataset = datasetMapper.selectById(datasetId);
        if (dataset == null || Boolean.TRUE.equals(dataset.getDeleted())) {
            throw BizException.notFound("数据集");
        }
        access.requireManager(dataset.getProjectId());
        if (!"SEQUENCE".equals(dataset.getType())) {
            throw new BizException("仅序列类型的数据集可以创建序列");
        }
        if (sequenceMapper.selectCount(new LambdaQueryWrapper<Sequence>()
                .eq(Sequence::getDatasetId, datasetId)
                .eq(Sequence::getName, req.name().trim())) > 0) {
            throw BizException.conflict("序列名称已存在");
        }
        Sequence sequence = new Sequence();
        sequence.setDatasetId(datasetId);
        sequence.setName(req.name().trim());
        sequence.setFrameCount(0);
        sequence.setFps(req.fps());
        sequence.setStartFrameIndex(req.startFrameIndex() == null ? 0 : req.startFrameIndex());
        sequence.setHasImage(false);
        sequence.setHasCalibration(false);
        sequence.setDescription(req.description());
        sequenceMapper.insert(sequence);
        auditService.log("CREATE", "SEQUENCE", sequence.getId(), Map.of("name", sequence.getName()));
        return sequenceMapper.findVo(sequence.getId());
    }

    public SequenceVo update(String sequenceId, SequenceRequest req) {
        SequenceContext ctx = requireSequenceManager(sequenceId);
        Sequence sequence = ctx.sequence();
        if (StringUtils.hasText(req.name()) && !req.name().trim().equals(sequence.getName())) {
            if (sequenceMapper.selectCount(new LambdaQueryWrapper<Sequence>()
                    .eq(Sequence::getDatasetId, sequence.getDatasetId())
                    .eq(Sequence::getName, req.name().trim())
                    .ne(Sequence::getId, sequenceId)) > 0) {
                throw BizException.conflict("序列名称已存在");
            }
            sequence.setName(req.name().trim());
        }
        if (req.fps() != null) {
            sequence.setFps(req.fps());
        }
        if (req.startFrameIndex() != null) {
            sequence.setStartFrameIndex(req.startFrameIndex());
        }
        if (req.description() != null) {
            sequence.setDescription(req.description());
        }
        sequenceMapper.updateById(sequence);
        auditService.log("UPDATE", "SEQUENCE", sequenceId, null);
        return sequenceMapper.findVo(sequenceId);
    }

    @Transactional
    public void delete(String sequenceId) {
        SequenceContext ctx = requireSequenceManager(sequenceId);
        purgeService.deleteSequenceContent(sequenceId);
        auditService.log("DELETE", "SEQUENCE", sequenceId, Map.of("name", ctx.sequence().getName()));
    }

    public void markHasImage(String sequenceId, boolean hasImage) {
        Sequence sequence = sequenceMapper.selectById(sequenceId);
        if (sequence != null) {
            sequence.setHasImage(hasImage);
            sequenceMapper.updateById(sequence);
        }
    }

    public void markHasCalibration(String sequenceId, boolean hasCalibration) {
        Sequence sequence = sequenceMapper.selectById(sequenceId);
        if (sequence != null) {
            sequence.setHasCalibration(hasCalibration);
            sequenceMapper.updateById(sequence);
        }
    }

    public void refreshFrameCount(String sequenceId) {
        sequenceMapper.refreshFrameCount(sequenceId);
    }

    public int nextFrameIndex(String sequenceId, Integer startFrameIndex) {
        Sequence sequence = sequenceMapper.selectById(sequenceId);
        if (sequence == null) {
            throw BizException.notFound("序列");
        }
        Integer max = sequenceMapper.selectFrameMax(sequenceId);
        int fallback = startFrameIndex != null ? startFrameIndex
                : (sequence.getStartFrameIndex() == null ? 0 : sequence.getStartFrameIndex());
        return max == null ? fallback : max + 1;
    }
}
