package com.pclabel.project;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pclabel.annotation.AnnotationTask;
import com.pclabel.annotation.TaskMapper;
import com.pclabel.audit.AuditService;
import com.pclabel.common.BizException;
import com.pclabel.common.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class LabelService {
    private static final Set<String> SHAPE_TYPES = Set.of("BOX", "SEGMENT", "POLYGON", "IMAGE_BOX");
    private static final Set<String> GEOMETRY_CHECKS = Set.of("OFF", "WARN", "BLOCK");
    private static final Set<String> ACTIVE_TASK_STATUSES = Set.of("CREATED", "IN_PROGRESS", "SUBMITTED");
    private static final Pattern CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{0,63}$");
    private static final Pattern COLOR_PATTERN = Pattern.compile("^#[0-9a-fA-F]{6}$");
    private static final Pattern HOTKEY_PATTERN = Pattern.compile("^[A-Za-z0-9+_-]{1,16}$");
    private static final Comparator<LabelClass> ORDER = Comparator
            .comparing((LabelClass n) -> n.getSortOrder() == null ? 0 : n.getSortOrder())
            .thenComparing(n -> n.getName() == null ? "" : n.getName());

    private final LabelClassMapper labelMapper;
    private final LabelSchemeService schemeService;
    private final ProjectAccess access;
    private final AuditService auditService;
    private final TaskMapper taskMapper;
    private final ObjectMapper objectMapper;

    public List<LabelClass> list(String projectId, boolean annotatableOnly) {
        access.requireMember(projectId);
        List<LabelClass> all = decorate(loadProjectLabels(projectId), schemeService.ensureScheme(projectId));
        if (!annotatableOnly) {
            return all;
        }
        return all.stream().filter(n -> Boolean.TRUE.equals(n.getAnnotatable())).toList();
    }

    public List<LabelClass> tree(String projectId, boolean includeDisabled) {
        access.requireMember(projectId);
        List<LabelClass> all = decorate(loadProjectLabels(projectId), schemeService.ensureScheme(projectId));
        return buildTree(all, includeDisabled);
    }

    @Transactional
    public LabelClass create(String projectId, LabelNodeRequest req) {
        access.requireManager(projectId);
        assertSchemeEditable(projectId);
        LabelScheme scheme = schemeService.ensureScheme(projectId);
        LabelClass parent = parent(projectId, req.parentId());
        int level = parent == null ? 1 : levelOf(parent) + 1;
        if (level > 3) {
            throw new BizException("最多支持三级标注体系");
        }
        assertCanAddChild(parent);
        long count = labelMapper.selectCount(new LambdaQueryWrapper<LabelClass>()
                .eq(LabelClass::getProjectId, projectId));
        int maxNodes = scheme.getMaxNodes() == null ? 2000 : scheme.getMaxNodes();
        if (count >= maxNodes) {
            throw new BizException("标签节点数量已达到上限 " + maxNodes);
        }
        validateCommon(projectId, req, null);
        validateSiblingName(projectId, req.parentId(), req.name(), null);
        String code = generateCode(projectId, req.code(), req.name(), null);
        LabelClass node = new LabelClass();
        node.setProjectId(projectId);
        apply(node, parent, level, code, req);
        if (req.sortOrder() == null) {
            node.setSortOrder(nextSiblingOrder(projectId, req.parentId()));
        }
        labelMapper.insert(node);
        schemeService.bumpVersion(projectId);
        auditService.log("CREATE", "LABEL", node.getId(), Map.of("name", node.getName(), "code", node.getCode()));
        return node;
    }

    @Transactional
    public LabelClass update(String projectId, String labelId, LabelNodeRequest req) {
        access.requireManager(projectId);
        assertSchemeEditable(projectId);
        LabelClass node = get(projectId, labelId);
        LabelClass parent = parent(projectId, req.parentId());
        int level = parent == null ? 1 : levelOf(parent) + 1;
        if (level > 3) {
            throw new BizException("最多支持三级标注体系");
        }
        validateCommon(projectId, req, labelId);
        validateSiblingName(projectId, req.parentId(), req.name(), labelId);

        String oldPath = node.getPath();
        String oldDisplayPath = node.getDisplayPath();
        String oldName = node.getName();
        String oldEnglishName = node.getEnglishName();
        int oldLevel = levelOf(node);
        boolean parentChanged = !Objects.equals(node.getParentId(), req.parentId());
        String normalizedCode = StringUtils.hasText(req.code()) ? normalizeCode(req.code()) : node.getCode();
        boolean codeChanged = !normalizedCode.equals(node.getCode());
        long refs = labelMapper.countAnnotations(labelId) + labelMapper.countTracks(labelId);
        if ((parentChanged || codeChanged) && refs > 0) {
            throw BizException.conflict("该类别已被标注引用，不能移动或修改编码");
        }
        if (parentChanged) {
            assertCanAddChild(parent);
        }
        if (Boolean.TRUE.equals(req.allowAnnotate())) {
            long children = labelMapper.selectCount(new LambdaQueryWrapper<LabelClass>()
                    .eq(LabelClass::getProjectId, projectId)
                    .eq(LabelClass::getParentId, labelId));
            if (children > 0) {
                throw new BizException("该节点存在子节点，不能开启标注");
            }
        }
        String code = codeChanged ? generateCode(projectId, normalizedCode, req.name(), labelId) : node.getCode();
        apply(node, parent, level, code, req);
        labelMapper.updateById(node);
        if (parentChanged || codeChanged || !Objects.equals(oldName, node.getName())
                || !Objects.equals(oldEnglishName, node.getEnglishName())) {
            rebuildDescendants(node, oldPath, oldDisplayPath, oldLevel);
        }
        schemeService.bumpVersion(projectId);
        auditService.log("UPDATE", "LABEL", labelId, null);
        return node;
    }

    @Transactional
    public void delete(String projectId, String labelId) {
        access.requireManager(projectId);
        assertSchemeEditable(projectId);
        LabelClass node = get(projectId, labelId);
        long children = labelMapper.selectCount(new LambdaQueryWrapper<LabelClass>()
                .eq(LabelClass::getProjectId, projectId)
                .eq(LabelClass::getParentId, labelId));
        if (children > 0) {
            throw new BizException("请先删除或迁移该类别下的子类别");
        }
        long refs = labelMapper.countAnnotations(labelId) + labelMapper.countTracks(labelId);
        if (refs > 0) {
            node.setEnabled(false);
            labelMapper.updateById(node);
        } else {
            labelMapper.deleteById(labelId);
        }
        schemeService.bumpVersion(projectId);
        auditService.log("DELETE", "LABEL", labelId, Map.of("disabled", refs > 0));
    }

    @Transactional
    public void reorder(String projectId, LabelReorderRequest req) {
        access.requireManager(projectId);
        assertSchemeEditable(projectId);
        List<LabelClass> siblings = labelMapper.selectList(new LambdaQueryWrapper<LabelClass>()
                .eq(LabelClass::getProjectId, projectId)
                .eq(req.parentId() != null, LabelClass::getParentId, req.parentId())
                .isNull(req.parentId() == null, LabelClass::getParentId));
        Map<String, LabelClass> byId = siblings.stream().collect(Collectors.toMap(LabelClass::getId, n -> n));
        for (String id : req.orderedIds()) {
            if (!byId.containsKey(id)) {
                throw new BizException("排序节点不属于同一父类别");
            }
        }
        int order = 0;
        for (String id : req.orderedIds()) {
            LabelClass node = byId.get(id);
            node.setSortOrder(order++);
            labelMapper.updateById(node);
        }
        schemeService.bumpVersion(projectId);
    }

    public LabelClass get(String projectId, String labelId) {
        LabelClass node = labelMapper.selectById(labelId);
        if (node == null || !projectId.equals(node.getProjectId())) {
            throw BizException.notFound("标签类别");
        }
        return node;
    }

    public Map<String, Object> exportTree(String projectId) {
        List<LabelClass> roots = tree(projectId, false);
        LabelScheme scheme = schemeService.ensureScheme(projectId);
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", 1);
        root.put("levelNames", List.of(scheme.getLevel1Name(), scheme.getLevel2Name(), scheme.getLevel3Name()));
        Map<String, Object> rules = new LinkedHashMap<>();
        rules.put("leafOnly", Boolean.TRUE.equals(scheme.getLeafOnly()));
        rules.put("requireFullDepth", Boolean.TRUE.equals(scheme.getRequireFullDepth()));
        rules.put("allowEarlyLeaf", Boolean.TRUE.equals(scheme.getAllowEarlyLeaf()));
        rules.put("geometryCheck", scheme.getGeometryCheck());
        root.put("rules", rules);
        root.put("nodes", roots.stream().map(this::nodeJson).toList());
        return root;
    }

    @Transactional
    public Map<String, Object> importTree(String projectId, LabelTreeImportRequest req) {
        access.requireManager(projectId);
        assertSchemeEditable(projectId);
        String mode = StringUtils.hasText(req.mode()) ? req.mode().trim().toLowerCase() : "merge";
        if (!Set.of("merge", "replace", "dryrun").contains(mode)) {
            throw new BizException("导入模式只能为 merge、replace 或 dryRun");
        }
        boolean dryRun = "dryrun".equals(mode);
        if ("replace".equals(mode) && !dryRun) {
            long refs = labelMapper.countAnnotationsByProject(projectId) + labelMapper.countTracksByProject(projectId);
            if (refs > 0) {
                throw BizException.conflict("项目已有标注数据，不能使用 replace 模式");
            }
            labelMapper.delete(new LambdaQueryWrapper<LabelClass>().eq(LabelClass::getProjectId, projectId));
        }
        List<String> actions = new ArrayList<>();
        if (req.nodes() != null) {
            for (LabelTreeImportRequest.LabelNodeImport node : req.nodes()) {
                importNode(projectId, null, node, 1, actions, dryRun, "replace".equals(mode));
            }
        }
        if (!dryRun) {
            schemeService.bumpVersion(projectId);
            auditService.log("IMPORT", "LABEL", projectId, Map.of("mode", mode, "actions", actions.size()));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("mode", mode);
        result.put("dryRun", dryRun);
        result.put("actions", actions);
        return result;
    }

    public LabelResolution resolveForAnnotation(String projectId, String labelId) {
        LabelResolution resolution = resolve(projectId, labelId);
        LabelClass node = resolution.node();
        List<LabelClass> all = loadProjectLabels(projectId);
        Map<String, LabelClass> byId = all.stream().collect(Collectors.toMap(LabelClass::getId, n -> n));
        if (!isEffectivelyEnabled(node, byId)) {
            throw new BizException("标签类别已停用");
        }
        if (!isAnnotatable(node, byId, childrenMap(all), resolution.scheme())) {
            throw new BizException("请选择可标注的叶子类别");
        }
        return resolution;
    }

    public LabelResolution resolveExisting(String projectId, String labelId) {
        return resolve(projectId, labelId);
    }

    private LabelResolution resolve(String projectId, String labelId) {
        access.requireMember(projectId);
        List<LabelClass> all = loadProjectLabels(projectId);
        Map<String, LabelClass> byId = all.stream().collect(Collectors.toMap(LabelClass::getId, n -> n));
        LabelClass node = byId.get(labelId);
        if (node == null) {
            throw BizException.notFound("标签类别");
        }
        LabelScheme scheme = schemeService.ensureScheme(projectId);
        return new LabelResolution(node, scheme, mergeAttributes(node, byId),
                resolveGeometrySchema(node, byId), resolveGeometryCheck(node, scheme));
    }

    public Map<String, Object> validateAndFillAttributes(LabelResolution resolution, Map<String, Object> attributes) {
        Map<String, Object> result = attributes == null ? new LinkedHashMap<>()
                : new LinkedHashMap<>(attributes);
        Map<String, Object> schema = resolution.attributeSchema();
        if (schema == null || schema.isEmpty()) {
            return result;
        }
        boolean enforceRequired = Boolean.TRUE.equals(resolution.scheme().getDefaultAttributesRequired());
        for (Map.Entry<String, Object> entry : schema.entrySet()) {
            String key = entry.getKey();
            if (!(entry.getValue() instanceof Map<?, ?> raw)) {
                continue;
            }
            Map<String, Object> field = castMap(raw);
            Object value = result.get(key);
            boolean missing = value == null || (value instanceof String s && s.isBlank());
            if (missing) {
                Object defaultValue = field.get("default");
                if (defaultValue != null) {
                    result.put(key, defaultValue);
                } else if (enforceRequired && Boolean.TRUE.equals(field.get("required"))) {
                    throw new BizException("属性「" + fieldTitle(key, field) + "」不能为空");
                }
                continue;
            }
            validateAttributeValue(key, field, value);
        }
        return result;
    }

    public void checkGeometry(LabelResolution resolution, Map<String, Object> data) {
        if (data == null || resolution.geometrySchema() == null || resolution.geometrySchema().isBlank()) {
            return;
        }
        if (!"BOX".equalsIgnoreCase(String.valueOf(data.getOrDefault("type", "BOX")))) {
            return;
        }
        String enforce = resolution.geometryCheck();
        if ("OFF".equals(enforce)) {
            return;
        }
        Object sizeValue = data.get("size");
        if (!(sizeValue instanceof List<?> size) || size.size() < 3) {
            return;
        }
        Map<String, Object> schema = parseObject(resolution.geometrySchema(), "几何约束");
        Object sizeRule = schema.get("size");
        if (!(sizeRule instanceof Map<?, ?> raw)) {
            return;
        }
        Map<String, Object> rules = castMap(raw);
        List<String> violations = new ArrayList<>();
        String[] names = {"length", "width", "height"};
        for (int i = 0; i < 3; i++) {
            Object range = rules.get(names[i]);
            if (!(range instanceof List<?> list) || list.size() < 2) {
                continue;
            }
            double value = number(size.get(i));
            double min = number(list.get(0));
            double max = number(list.get(1));
            if (value < min || value > max) {
                violations.add(String.format("%s %.2f 不在 [%.2f, %.2f] 内", names[i], value, min, max));
            }
        }
        if (violations.isEmpty()) {
            return;
        }
        String message = "几何尺寸不符合类别约束：" + String.join("；", violations);
        if ("BLOCK".equals(enforce)) {
            throw new BizException(message);
        }
        log.warn("{} (category={})", message, resolution.node().getDisplayPath());
    }

    public boolean isAnnotatableNode(String projectId, String labelId) {
        List<LabelClass> all = loadProjectLabels(projectId);
        Map<String, LabelClass> byId = all.stream().collect(Collectors.toMap(LabelClass::getId, n -> n));
        LabelClass node = byId.get(labelId);
        return node != null && isAnnotatable(node, byId, childrenMap(all), schemeService.ensureScheme(projectId));
    }

    public String labelDisplayName(String projectId, String labelId) {
        LabelClass node = labelMapper.selectById(labelId);
        if (node == null || !projectId.equals(node.getProjectId())) {
            return null;
        }
        return node.getDisplayPath();
    }

    public Map<String, Object> resolvedAttributeSchema(String projectId, String labelId) {
        List<LabelClass> all = loadProjectLabels(projectId);
        Map<String, LabelClass> byId = all.stream().collect(Collectors.toMap(LabelClass::getId, n -> n));
        LabelClass node = byId.get(labelId);
        if (node == null) {
            return Map.of();
        }
        return mergeAttributes(node, byId);
    }

    private List<LabelClass> loadProjectLabels(String projectId) {
        return labelMapper.selectList(new LambdaQueryWrapper<LabelClass>()
                .eq(LabelClass::getProjectId, projectId)
                .orderByAsc(LabelClass::getLevel)
                .orderByAsc(LabelClass::getSortOrder)
                .orderByAsc(LabelClass::getName));
    }

    private List<LabelClass> decorate(List<LabelClass> all, LabelScheme scheme) {
        Map<String, LabelClass> byId = all.stream().collect(Collectors.toMap(LabelClass::getId, n -> n));
        Map<String, List<LabelClass>> children = childrenMap(all);
        for (LabelClass node : all) {
            node.setEffectiveEnabled(isEffectivelyEnabled(node, byId));
            node.setResolvedColor(resolveColor(node, byId));
            node.setResolvedAttributeSchema(mergeAttributes(node, byId));
            node.setAnnotatable(isAnnotatable(node, byId, children, scheme));
            node.setChildren(null);
        }
        return all;
    }

    private List<LabelClass> buildTree(List<LabelClass> all, boolean includeDisabled) {
        Map<String, LabelClass> byId = all.stream().collect(Collectors.toMap(LabelClass::getId, n -> n));
        List<LabelClass> roots = new ArrayList<>();
        Set<String> rootIds = new HashSet<>();
        for (LabelClass node : all) {
            if (!includeDisabled && !Boolean.TRUE.equals(node.getEffectiveEnabled())) {
                continue;
            }
            if (node.getParentId() == null || !byId.containsKey(node.getParentId())) {
                roots.add(node);
                rootIds.add(node.getId());
            }
        }
        for (LabelClass node : all) {
            if (rootIds.contains(node.getId())) {
                continue;
            }
            if (!includeDisabled && !Boolean.TRUE.equals(node.getEffectiveEnabled())) {
                continue;
            }
            LabelClass parentNode = byId.get(node.getParentId());
            if (parentNode != null) {
                if (parentNode.getChildren() == null) {
                    parentNode.setChildren(new ArrayList<>());
                }
                parentNode.getChildren().add(node);
            }
        }
        roots.sort(ORDER);
        sortChildren(roots);
        return roots;
    }

    private void sortChildren(List<LabelClass> nodes) {
        for (LabelClass node : nodes) {
            if (node.getChildren() != null) {
                node.getChildren().sort(ORDER);
                sortChildren(node.getChildren());
            }
        }
    }

    private Map<String, Object> nodeJson(LabelClass node) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("code", node.getCode());
        item.put("name", node.getName());
        item.put("englishName", node.getEnglishName());
        item.put("color", node.getColor());
        item.put("exportName", node.getExportName());
        item.put("hotkey", node.getHotkey());
        item.put("attributeSchema", node.getAttributeSchema());
        item.put("geometrySchema", node.getGeometrySchema());
        item.put("allowAnnotate", node.getAllowAnnotate());
        if (node.getChildren() != null && !node.getChildren().isEmpty()) {
            item.put("children", node.getChildren().stream().map(this::nodeJson).toList());
        }
        return item;
    }

    private void importNode(String projectId, LabelClass parent, LabelTreeImportRequest.LabelNodeImport input,
                            int level, List<String> actions, boolean dryRun, boolean replaceMode) {
        if (level > 3) {
            throw new BizException("导入模板超过三级");
        }
        if (!StringUtils.hasText(input.name())) {
            throw new BizException("导入节点名称不能为空");
        }
        String code = generateCode(projectId, input.code(), input.name(), null);
        LabelClass existing = null;
        if (!replaceMode && StringUtils.hasText(input.code())) {
            existing = labelMapper.selectOne(new LambdaQueryWrapper<LabelClass>()
                    .eq(LabelClass::getProjectId, projectId)
                    .eq(LabelClass::getCode, normalizeCode(input.code()))
                    .last("LIMIT 1"));
        }
        LabelClass node;
        if (existing != null) {
            if (!dryRun) {
                existing.setName(input.name().trim());
                existing.setEnglishName(StringUtils.hasText(input.englishName()) ? input.englishName().trim() : null);
                existing.setColor(input.color());
                existing.setInheritColor(!StringUtils.hasText(input.color()));
                existing.setExportName(input.exportName());
                existing.setHotkey(input.hotkey());
                existing.setAttributeSchema(input.attributeSchema());
                existing.setGeometrySchema(input.geometrySchema());
                if (input.allowAnnotate() != null) {
                    long childCount = labelMapper.selectCount(new LambdaQueryWrapper<LabelClass>()
                            .eq(LabelClass::getProjectId, projectId)
                            .eq(LabelClass::getParentId, existing.getId()));
                    existing.setAllowAnnotate(input.allowAnnotate() && childCount == 0);
                }
                existing.setDisplayPath(displayPathOf(existing.getParentId(), existing.getName(),
                        existing.getEnglishName(), projectId));
                labelMapper.updateById(existing);
            }
            node = existing;
            actions.add("update " + node.getCode());
        } else {
            node = new LabelClass();
            node.setProjectId(projectId);
            node.setId(UUID.randomUUID().toString().replace("-", ""));
            applyImported(node, parent, level, code, input);
            if (!dryRun) {
                labelMapper.insert(node);
            }
            actions.add("create " + node.getCode());
        }
        if (input.children() != null) {
            for (LabelTreeImportRequest.LabelNodeImport child : input.children()) {
                importNode(projectId, node, child, level + 1, actions, dryRun, replaceMode);
            }
        }
    }

    private void applyImported(LabelClass node, LabelClass parent, int level, String code,
                               LabelTreeImportRequest.LabelNodeImport input) {
        node.setParentId(parent == null ? null : parent.getId());
        node.setLevel(level);
        node.setCode(code);
        node.setName(input.name().trim());
        node.setEnglishName(StringUtils.hasText(input.englishName()) ? input.englishName().trim() : null);
        node.setPath(parent == null ? "/" + code : parent.getPath() + "/" + code);
        node.setDisplayPath(parent == null ? displayLabel(node.getName(), node.getEnglishName())
                : parent.getDisplayPath() + "/" + displayLabel(node.getName(), node.getEnglishName()));
        node.setColor(input.color());
        node.setInheritColor(!StringUtils.hasText(input.color()));
        node.setShapeType("BOX");
        boolean hasChildren = input.children() != null && !input.children().isEmpty();
        boolean annotatable = input.allowAnnotate() == null ? level == 3 : input.allowAnnotate();
        node.setAllowAnnotate(annotatable && !hasChildren);
        node.setAttributeSchema(input.attributeSchema());
        node.setGeometrySchema(input.geometrySchema());
        node.setExportName(input.exportName());
        node.setHotkey(input.hotkey());
        node.setSortOrder(0);
        node.setEnabled(true);
    }

    private String displayPathOf(String parentId, String name, String englishName, String projectId) {
        if (parentId == null) {
            return displayLabel(name, englishName);
        }
        LabelClass parent = labelMapper.selectById(parentId);
        if (parent == null || !projectId.equals(parent.getProjectId())) {
            return displayLabel(name, englishName);
        }
        return parent.getDisplayPath() + "/" + displayLabel(name, englishName);
    }

    private String displayLabel(String name, String englishName) {
        return StringUtils.hasText(englishName) ? name.trim() + " " + englishName.trim() : name.trim();
    }

    private void apply(LabelClass node, LabelClass parent, int level, String code, LabelNodeRequest req) {
        String name = req.name().trim();
        String englishName = StringUtils.hasText(req.englishName()) ? req.englishName().trim() : null;
        node.setParentId(parent == null ? null : parent.getId());
        node.setLevel(level);
        node.setCode(code);
        node.setName(name);
        node.setEnglishName(englishName);
        String displayLabel = displayLabel(name, englishName);
        node.setPath(parent == null ? "/" + code : parent.getPath() + "/" + code);
        node.setDisplayPath(parent == null ? displayLabel : parent.getDisplayPath() + "/" + displayLabel);
        node.setColor(StringUtils.hasText(req.color()) ? req.color().trim() : null);
        node.setInheritColor(req.inheritColor() != null ? req.inheritColor() : !StringUtils.hasText(req.color()));
        node.setIcon(req.icon());
        node.setShapeType(StringUtils.hasText(req.shapeType()) ? req.shapeType().trim().toUpperCase() : "BOX");
        boolean annotatable = req.allowAnnotate() == null ? level == 3 : req.allowAnnotate();
        node.setAllowAnnotate(annotatable);
        node.setAttributeSchema(StringUtils.hasText(req.attributeSchema()) ? req.attributeSchema() : null);
        node.setGeometrySchema(StringUtils.hasText(req.geometrySchema()) ? req.geometrySchema() : null);
        node.setExportName(StringUtils.hasText(req.exportName()) ? req.exportName().trim() : null);
        node.setHotkey(StringUtils.hasText(req.hotkey()) ? req.hotkey().trim() : null);
        node.setDescription(req.description());
        if (req.sortOrder() != null) {
            node.setSortOrder(req.sortOrder());
        } else if (node.getSortOrder() == null) {
            node.setSortOrder(0);
        }
        node.setEnabled(req.enabled() == null || req.enabled());
    }

    private int nextSiblingOrder(String projectId, String parentId) {
        List<LabelClass> siblings = labelMapper.selectList(new LambdaQueryWrapper<LabelClass>()
                .eq(LabelClass::getProjectId, projectId)
                .eq(parentId != null, LabelClass::getParentId, parentId)
                .isNull(parentId == null, LabelClass::getParentId));
        return siblings.stream()
                .map(LabelClass::getSortOrder)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(-1) + 1;
    }

    private void rebuildDescendants(LabelClass node, String oldPath, String oldDisplayPath, int oldLevel) {
        if (oldPath == null) {
            return;
        }
        List<LabelClass> all = loadProjectLabels(node.getProjectId());
        String prefix = oldPath + "/";
        int levelDelta = levelOf(node) - oldLevel;
        for (LabelClass descendant : all) {
            if (descendant.getId().equals(node.getId()) || descendant.getPath() == null
                    || !descendant.getPath().startsWith(prefix)) {
                continue;
            }
            descendant.setPath(node.getPath() + descendant.getPath().substring(oldPath.length()));
            if (oldDisplayPath != null && descendant.getDisplayPath() != null
                    && descendant.getDisplayPath().startsWith(oldDisplayPath + "/")) {
                descendant.setDisplayPath(node.getDisplayPath()
                        + descendant.getDisplayPath().substring(oldDisplayPath.length()));
            }
            descendant.setLevel(levelOf(descendant) + levelDelta);
            labelMapper.updateById(descendant);
        }
    }

    private LabelClass parent(String projectId, String parentId) {
        if (!StringUtils.hasText(parentId)) {
            return null;
        }
        LabelClass parent = get(projectId, parentId);
        if (levelOf(parent) >= 3) {
            throw new BizException("三级类别不能再添加子类别");
        }
        return parent;
    }

    private int levelOf(LabelClass node) {
        return node.getLevel() == null ? 1 : node.getLevel();
    }

    private void validateCommon(String projectId, LabelNodeRequest req, String excludeId) {
        String name = req.name() == null ? "" : req.name().trim();
        if (name.isEmpty() || name.length() > 40) {
            throw new BizException("标签名称不能为空且不能超过 40 个字符");
        }
        if (StringUtils.hasText(req.color()) && !COLOR_PATTERN.matcher(req.color().trim()).matches()) {
            throw new BizException("颜色格式应为 #RRGGBB");
        }
        if (StringUtils.hasText(req.shapeType()) && !SHAPE_TYPES.contains(req.shapeType().trim().toUpperCase())) {
            throw new BizException("不支持的标签形状类型");
        }
        if (StringUtils.hasText(req.attributeSchema())) {
            validateAttributeSchema(req.attributeSchema());
        }
        if (StringUtils.hasText(req.geometrySchema())) {
            parseObject(req.geometrySchema(), "几何约束");
        }
        if (StringUtils.hasText(req.hotkey())) {
            String hotkey = req.hotkey().trim();
            if (!HOTKEY_PATTERN.matcher(hotkey).matches()) {
                throw new BizException("快捷键格式不正确");
            }
            LambdaQueryWrapper<LabelClass> wrapper = new LambdaQueryWrapper<LabelClass>()
                    .eq(LabelClass::getProjectId, projectId)
                    .eq(LabelClass::getHotkey, hotkey);
            if (excludeId != null) {
                wrapper.ne(LabelClass::getId, excludeId);
            }
            if (labelMapper.selectCount(wrapper) > 0) {
                throw BizException.conflict("快捷键已被其他类别使用");
            }
        }
    }

    private void validateSiblingName(String projectId, String parentId, String name, String excludeId) {
        LambdaQueryWrapper<LabelClass> wrapper = new LambdaQueryWrapper<LabelClass>()
                .eq(LabelClass::getProjectId, projectId)
                .eq(LabelClass::getName, name.trim())
                .eq(parentId != null, LabelClass::getParentId, parentId)
                .isNull(parentId == null, LabelClass::getParentId);
        if (excludeId != null) {
            wrapper.ne(LabelClass::getId, excludeId);
        }
        if (labelMapper.selectCount(wrapper) > 0) {
            throw BizException.conflict("同一父类别下名称已存在");
        }
    }

    private void validateAttributeSchema(String json) {
        try {
            Object parsed = objectMapper.readValue(json, Object.class);
            if (!(parsed instanceof Map<?, ?>) && !(parsed instanceof List<?>)) {
                throw new BizException("属性模板必须是 JSON 对象或数组");
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("属性模板不是合法 JSON");
        }
    }

    private String generateCode(String projectId, String requested, String name, String excludeId) {
        String base = StringUtils.hasText(requested) ? normalizeCode(requested) : sanitize(name);
        if (base.isEmpty()) {
            base = "n_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        }
        String candidate = base.length() > 48 ? base.substring(0, 48) : base;
        int suffix = 1;
        while (true) {
            LambdaQueryWrapper<LabelClass> wrapper = new LambdaQueryWrapper<LabelClass>()
                    .eq(LabelClass::getProjectId, projectId)
                    .eq(LabelClass::getCode, candidate);
            if (excludeId != null) {
                wrapper.ne(LabelClass::getId, excludeId);
            }
            if (labelMapper.selectCount(wrapper) == 0) {
                return candidate;
            }
            suffix++;
            candidate = base.substring(0, Math.min(base.length(), 48)) + "_" + suffix;
        }
    }

    private String normalizeCode(String raw) {
        String value = raw == null ? "" : raw.trim().toLowerCase()
                .replaceAll("[^a-z0-9_]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_+|_+$", "");
        if (value.isEmpty()) {
            return "";
        }
        if (!Character.isLetter(value.charAt(0))) {
            value = "n_" + value;
        }
        return value;
    }

    private String sanitize(String name) {
        String base = name == null ? "" : name.trim().toLowerCase()
                .replaceAll("[^a-z0-9_]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_+|_+$", "");
        if (!base.isEmpty() && !Character.isLetter(base.charAt(0))) {
            base = "n_" + base;
        }
        if (!base.isEmpty() && !CODE_PATTERN.matcher(base).matches()) {
            base = "n_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        }
        return base;
    }

    private Map<String, List<LabelClass>> childrenMap(List<LabelClass> all) {
        Map<String, List<LabelClass>> children = new HashMap<>();
        for (LabelClass node : all) {
            if (node.getParentId() != null) {
                children.computeIfAbsent(node.getParentId(), k -> new ArrayList<>()).add(node);
            }
        }
        return children;
    }

    private boolean isEffectivelyEnabled(LabelClass node, Map<String, LabelClass> byId) {
        LabelClass current = node;
        Set<String> visited = new HashSet<>();
        while (current != null && visited.add(current.getId())) {
            if (Boolean.FALSE.equals(current.getEnabled())) {
                return false;
            }
            current = current.getParentId() == null ? null : byId.get(current.getParentId());
        }
        return true;
    }

    private void assertCanAddChild(LabelClass parent) {
        if (parent != null && Boolean.TRUE.equals(parent.getAllowAnnotate())) {
            throw new BizException("已开启标注的节点不能创建子节点");
        }
    }

    private boolean isAnnotatable(LabelClass node, Map<String, LabelClass> byId,
                                  Map<String, List<LabelClass>> children, LabelScheme scheme) {
        if (!Boolean.TRUE.equals(node.getAllowAnnotate()) || !isEffectivelyEnabled(node, byId)) {
            return false;
        }
        boolean hasEnabledChild = children.getOrDefault(node.getId(), List.of()).stream()
                .anyMatch(child -> Boolean.TRUE.equals(child.getEnabled()) && isEffectivelyEnabled(child, byId));
        if (Boolean.TRUE.equals(scheme.getLeafOnly()) && hasEnabledChild) {
            return false;
        }
        int level = levelOf(node);
        if (Boolean.TRUE.equals(scheme.getRequireFullDepth()) && level != 3) {
            return false;
        }
        return Boolean.TRUE.equals(scheme.getRequireFullDepth())
                || Boolean.TRUE.equals(scheme.getAllowEarlyLeaf())
                || Boolean.TRUE.equals(scheme.getLeafOnly())
                || level == 3;
    }

    private List<LabelClass> chain(LabelClass node, Map<String, LabelClass> byId) {
        List<LabelClass> chain = new ArrayList<>();
        LabelClass current = node;
        Set<String> visited = new HashSet<>();
        while (current != null && visited.add(current.getId())) {
            chain.add(0, current);
            current = current.getParentId() == null ? null : byId.get(current.getParentId());
        }
        return chain;
    }

    private String resolveColor(LabelClass node, Map<String, LabelClass> byId) {
        for (LabelClass current : reversed(chain(node, byId))) {
            if (StringUtils.hasText(current.getColor())
                    && (!Boolean.TRUE.equals(current.getInheritColor()) || current == node)) {
                return current.getColor();
            }
        }
        for (LabelClass current : reversed(chain(node, byId))) {
            if (StringUtils.hasText(current.getColor())) {
                return current.getColor();
            }
        }
        return "#FF0000";
    }

    private List<LabelClass> reversed(List<LabelClass> list) {
        List<LabelClass> copy = new ArrayList<>(list);
        java.util.Collections.reverse(copy);
        return copy;
    }

    private Map<String, Object> mergeAttributes(LabelClass node, Map<String, LabelClass> byId) {
        Map<String, Object> merged = new LinkedHashMap<>();
        for (LabelClass current : chain(node, byId)) {
            merged.putAll(parseAttributeSchema(current.getAttributeSchema()));
        }
        return merged;
    }

    private Map<String, Object> parseAttributeSchema(String json) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (!StringUtils.hasText(json)) {
            return result;
        }
        try {
            Object parsed = objectMapper.readValue(json, Object.class);
            if (parsed instanceof Map<?, ?> map) {
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    result.put(String.valueOf(entry.getKey()), entry.getValue());
                }
            } else if (parsed instanceof List<?> list) {
                for (Object item : list) {
                    if (!(item instanceof Map<?, ?> raw)) {
                        continue;
                    }
                    Map<String, Object> field = new LinkedHashMap<>(castMap(raw));
                    Object key = field.get("key");
                    if (key == null) {
                        continue;
                    }
                    Map<String, Object> normalized = new LinkedHashMap<>(field);
                    if (!normalized.containsKey("title") && field.get("label") != null) {
                        normalized.put("title", field.get("label"));
                    }
                    if ("select".equals(normalized.get("type"))) {
                        normalized.put("type", "enum");
                        normalized.putIfAbsent("values", field.get("options"));
                    }
                    result.put(String.valueOf(key), normalized);
                }
            }
        } catch (Exception e) {
            log.warn("Invalid attribute schema: {}", e.getMessage());
        }
        return result;
    }

    private String resolveGeometrySchema(LabelClass node, Map<String, LabelClass> byId) {
        for (LabelClass current : reversed(chain(node, byId))) {
            if (StringUtils.hasText(current.getGeometrySchema())) {
                return current.getGeometrySchema();
            }
        }
        return null;
    }

    private String resolveGeometryCheck(LabelClass node, LabelScheme scheme) {
        String enforce = null;
        if (StringUtils.hasText(node.getGeometrySchema())) {
            Map<String, Object> schema = parseObjectQuietly(node.getGeometrySchema());
            Object value = schema.get("enforce");
            if (value != null) {
                enforce = String.valueOf(value).toUpperCase();
            }
        }
        if (!StringUtils.hasText(enforce) || !GEOMETRY_CHECKS.contains(enforce)) {
            enforce = scheme.getGeometryCheck() == null ? "WARN" : scheme.getGeometryCheck();
        }
        return GEOMETRY_CHECKS.contains(enforce) ? enforce : "WARN";
    }

    private void validateAttributeValue(String key, Map<String, Object> field, Object value) {
        String type = String.valueOf(field.getOrDefault("type", "text")).toLowerCase();
        switch (type) {
            case "enum", "select" -> {
                Object values = field.get("values") != null ? field.get("values") : field.get("options");
                if (values instanceof List<?> list && !list.isEmpty()) {
                    boolean matched = list.stream()
                            .anyMatch(v -> String.valueOf(v).equals(String.valueOf(value)));
                    if (!matched) {
                        throw new BizException("属性「" + fieldTitle(key, field) + "」取值不合法");
                    }
                }
            }
            case "number" -> {
                double number;
                try {
                    number = number(value);
                } catch (Exception e) {
                    throw new BizException("属性「" + fieldTitle(key, field) + "」必须是数字");
                }
                if (field.get("min") != null && number < number(field.get("min"))) {
                    throw new BizException("属性「" + fieldTitle(key, field) + "」小于最小值");
                }
                if (field.get("max") != null && number > number(field.get("max"))) {
                    throw new BizException("属性「" + fieldTitle(key, field) + "」大于最大值");
                }
            }
            case "boolean" -> {
                if (!(value instanceof Boolean) && !"true".equalsIgnoreCase(String.valueOf(value))
                        && !"false".equalsIgnoreCase(String.valueOf(value)) && !(value instanceof Number)) {
                    throw new BizException("属性「" + fieldTitle(key, field) + "」必须是布尔值");
                }
            }
            case "string", "text" -> {
                if (value instanceof Map || value instanceof List) {
                    throw new BizException("属性「" + fieldTitle(key, field) + "」必须是文本");
                }
                if (field.get("maxLength") != null
                        && String.valueOf(value).length() > number(field.get("maxLength"))) {
                    throw new BizException("属性「" + fieldTitle(key, field) + "」长度超出限制");
                }
            }
            default -> {
            }
        }
    }

    private String fieldTitle(String key, Map<String, Object> field) {
        Object title = field.get("title");
        return title == null ? key : String.valueOf(title);
    }

    private Map<String, Object> parseObject(String json, String field) {
        try {
            Map<String, Object> parsed = objectMapper.readValue(json,
                    new TypeReference<LinkedHashMap<String, Object>>() {
                    });
            if (parsed == null) {
                throw new BizException(field + "必须是 JSON 对象");
            }
            return parsed;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(field + "不是合法 JSON");
        }
    }

    private Map<String, Object> parseObjectQuietly(String json) {
        try {
            return parseObject(json, "几何约束");
        } catch (Exception e) {
            return Map.of();
        }
    }

    private Map<String, Object> castMap(Map<?, ?> raw) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    private double number(Object value) {
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        return Double.parseDouble(String.valueOf(value));
    }

    private void assertSchemeEditable(String projectId) {
        LabelScheme scheme = schemeService.ensureScheme(projectId);
        if (!Boolean.TRUE.equals(scheme.getLockSchemeWhenTaskActive())) {
            return;
        }
        long active = taskMapper.selectCount(new LambdaQueryWrapper<AnnotationTask>()
                .eq(AnnotationTask::getProjectId, projectId)
                .in(AnnotationTask::getStatus, ACTIVE_TASK_STATUSES));
        if (active > 0) {
            throw BizException.conflict("存在进行中的标注任务，标签体系结构已锁定");
        }
    }
}
