package com.pclabel.project;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pclabel.audit.AuditService;
import com.pclabel.common.BizException;
import com.pclabel.common.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class LabelSchemeService {
    private static final Set<String> GEOMETRY_CHECKS = Set.of("OFF", "WARN", "BLOCK");

    private final LabelSchemeMapper schemeMapper;
    private final LabelClassMapper labelMapper;
    private final ProjectAccess access;
    private final AuditService auditService;

    public LabelScheme get(String projectId) {
        access.requireMember(projectId);
        return ensureScheme(projectId);
    }

    public LabelScheme ensureScheme(String projectId) {
        LabelScheme scheme = schemeMapper.selectOne(new LambdaQueryWrapper<LabelScheme>()
                .eq(LabelScheme::getProjectId, projectId));
        if (scheme != null) {
            return scheme;
        }
        scheme = new LabelScheme();
        scheme.setProjectId(projectId);
        scheme.setName("默认标注体系");
        scheme.setVersion(1);
        scheme.setLevel1Name("一级类别");
        scheme.setLevel2Name("二级类别");
        scheme.setLevel3Name("三级类别");
        scheme.setLeafOnly(true);
        scheme.setRequireFullDepth(false);
        scheme.setAllowEarlyLeaf(true);
        scheme.setUnknownEnabled(true);
        scheme.setGeometryCheck("WARN");
        scheme.setMaxNodes(2000);
        scheme.setLockSchemeWhenTaskActive(false);
        scheme.setDefaultAttributesRequired(true);
        schemeMapper.insert(scheme);
        return scheme;
    }

    public LabelScheme update(String projectId, LabelSchemeRequest req) {
        access.requireManager(projectId);
        LabelScheme scheme = ensureScheme(projectId);
        if (req.version() != null && !req.version().equals(scheme.getVersion())) {
            throw BizException.conflict("标注体系已被他人修改，请刷新后重试");
        }
        apply(scheme, req);
        validate(projectId, scheme);
        scheme.setVersion(scheme.getVersion() == null ? 2 : scheme.getVersion() + 1);
        scheme.setUpdatedBy(SecurityUtils.currentUserId());
        schemeMapper.updateById(scheme);
        auditService.log("UPDATE", "LABEL_SCHEME", scheme.getId(), null);
        return scheme;
    }

    public void bumpVersion(String projectId) {
        LabelScheme scheme = ensureScheme(projectId);
        scheme.setVersion(scheme.getVersion() == null ? 2 : scheme.getVersion() + 1);
        scheme.setUpdatedBy(SecurityUtils.currentUserId());
        schemeMapper.updateById(scheme);
    }

    private void apply(LabelScheme scheme, LabelSchemeRequest req) {
        if (StringUtils.hasText(req.name())) {
            scheme.setName(req.name().trim());
        }
        List<String> names = req.levelNames();
        if (names != null) {
            if (names.size() != 3) {
                throw new BizException("必须提供三级名称");
            }
            scheme.setLevel1Name(trimTo(names.get(0), "一级类别"));
            scheme.setLevel2Name(trimTo(names.get(1), "二级类别"));
            scheme.setLevel3Name(trimTo(names.get(2), "三级类别"));
        }
        scheme.setLeafOnly(true);
        scheme.setRequireFullDepth(false);
        scheme.setAllowEarlyLeaf(true);
        if (req.unknownEnabled() != null) {
            scheme.setUnknownEnabled(req.unknownEnabled());
        }
        if (req.unknownNodeId() != null) {
            scheme.setUnknownNodeId(req.unknownNodeId().isBlank() ? null : req.unknownNodeId());
        }
        if (StringUtils.hasText(req.geometryCheck())) {
            scheme.setGeometryCheck(req.geometryCheck().trim().toUpperCase());
        }
        if (req.maxNodes() != null) {
            scheme.setMaxNodes(req.maxNodes());
        }
        if (req.lockSchemeWhenTaskActive() != null) {
            scheme.setLockSchemeWhenTaskActive(req.lockSchemeWhenTaskActive());
        }
        if (req.defaultAttributesRequired() != null) {
            scheme.setDefaultAttributesRequired(req.defaultAttributesRequired());
        }
    }

    private void validate(String projectId, LabelScheme scheme) {
        List.of(scheme.getLevel1Name(), scheme.getLevel2Name(), scheme.getLevel3Name()).forEach(name -> {
            if (!StringUtils.hasText(name) || name.length() > 12) {
                throw new BizException("层级名称不能为空且不能超过 12 个字符");
            }
        });
        if (!GEOMETRY_CHECKS.contains(scheme.getGeometryCheck())) {
            throw new BizException("几何校验策略只能为 OFF、WARN 或 BLOCK");
        }
        int max = scheme.getMaxNodes() == null ? 2000 : scheme.getMaxNodes();
        if (max < 50 || max > 10000) {
            throw new BizException("节点上限必须在 50 到 10000 之间");
        }
        scheme.setMaxNodes(max);
        if (StringUtils.hasText(scheme.getUnknownNodeId())) {
            LabelClass node = labelMapper.selectById(scheme.getUnknownNodeId());
            if (node == null || !projectId.equals(node.getProjectId())) {
                throw new BizException("未知类别节点不存在");
            }
        }
    }

    private String trimTo(String value, String fallback) {
        return StringUtils.hasText(value) ? value.trim() : fallback;
    }
}
