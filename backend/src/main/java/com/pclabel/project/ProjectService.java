package com.pclabel.project;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pclabel.audit.AuditService;
import com.pclabel.common.BizException;
import com.pclabel.common.PageResult;
import com.pclabel.common.SecurityUtils;
import com.pclabel.dataset.DatasetPurgeService;
import com.pclabel.user.SysUser;
import com.pclabel.user.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ProjectService {
    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper memberMapper;
    private final LabelClassMapper labelMapper;
    private final LabelSchemeMapper schemeMapper;
    private final LabelSchemeService schemeService;
    private final SysUserMapper userMapper;
    private final ProjectAccess access;
    private final AuditService auditService;
    private final DatasetPurgeService purgeService;

    public PageResult<ProjectVo> list(int page, int size, String keyword) {
        int p = Math.max(1, page);
        int s = Math.min(100, Math.max(1, size));
        String uid = SecurityUtils.currentUserId();
        boolean admin = SecurityUtils.isAdmin();
        List<Project> rows = projectMapper.pageForUser(uid, admin, keyword, s, (p - 1) * s);
        long total = projectMapper.countForUser(uid, admin, keyword);

        Map<String, String> ownerNames = new HashMap<>();
        List<String> ownerIds = rows.stream().map(Project::getOwnerId).filter(Objects::nonNull).distinct().toList();
        if (!ownerIds.isEmpty()) {
            for (SysUser user : userMapper.selectBatchIds(ownerIds)) {
                ownerNames.put(user.getId(), displayName(user));
            }
        }
        List<ProjectVo> list = rows.stream()
                .map(project -> toVo(project, ownerNames.get(project.getOwnerId()), roleFor(project, uid, admin)))
                .toList();
        return PageResult.of(total, list);
    }

    public ProjectVo get(String id) {
        access.requireMember(id);
        Project project = access.getProject(id);
        SysUser owner = project.getOwnerId() == null ? null : userMapper.selectById(project.getOwnerId());
        return toVo(project, owner == null ? null : displayName(owner), access.currentRole(id));
    }

    @Transactional
    public ProjectVo create(ProjectRequest req) {
        String uid = SecurityUtils.currentUserId();
        Project project = new Project();
        project.setName(req.name().trim());
        project.setDescription(req.description());
        project.setOwnerId(uid);
        project.setStatus(req.status() == null ? 1 : req.status());
        project.setDeleted(false);
        projectMapper.insert(project);

        ProjectMember member = new ProjectMember();
        member.setProjectId(project.getId());
        member.setUserId(uid);
        member.setProjectRole("OWNER");
        memberMapper.insert(member);

        seedDefaultLabels(project.getId());
        auditService.log("CREATE", "PROJECT", project.getId(), Map.of("name", project.getName()));
        return toVo(project, displayName(SecurityUtils.currentUser()), "OWNER");
    }

    public ProjectVo update(String id, ProjectRequest req) {
        access.requireManager(id);
        Project project = access.getProject(id);
        if (StringUtils.hasText(req.name())) {
            project.setName(req.name().trim());
        }
        if (req.description() != null) {
            project.setDescription(req.description());
        }
        if (req.status() != null) {
            project.setStatus(req.status());
        }
        projectMapper.updateById(project);
        auditService.log("UPDATE", "PROJECT", id, null);
        return get(id);
    }

    @Transactional
    public void delete(String id) {
        access.requireManager(id);
        Project project = access.getProject(id);
        String name = project.getName();
        purgeService.deleteProjectContent(id);
        auditService.log("DELETE", "PROJECT", id, Map.of("name", name));
    }

    public List<MemberVo> members(String projectId) {
        access.requireMember(projectId);
        return memberMapper.listMembers(projectId);
    }

    public MemberVo addMember(String projectId, MemberRequest req) {
        access.requireManager(projectId);
        SysUser user = userMapper.selectById(req.userId());
        if (user == null || !Boolean.TRUE.equals(user.getEnabled())) {
            throw BizException.notFound("用户");
        }
        Project project = access.getProject(projectId);
        if (project.getOwnerId().equals(req.userId())) {
            throw new BizException("项目负责人无需添加为成员");
        }
        String role = normalizeProjectRole(req.projectRole());
        ProjectMember existing = memberMapper.selectOne(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, projectId)
                .eq(ProjectMember::getUserId, req.userId()));
        if (existing == null) {
            ProjectMember member = new ProjectMember();
            member.setProjectId(projectId);
            member.setUserId(req.userId());
            member.setProjectRole(role);
            memberMapper.insert(member);
        } else {
            existing.setProjectRole(role);
            memberMapper.update(existing, new LambdaQueryWrapper<ProjectMember>()
                    .eq(ProjectMember::getProjectId, projectId)
                    .eq(ProjectMember::getUserId, req.userId()));
        }
        auditService.log("ADD_MEMBER", "PROJECT", projectId, Map.of("userId", req.userId(), "role", role));
        return memberMapper.listMembers(projectId).stream()
                .filter(m -> m.userId().equals(req.userId()))
                .findFirst().orElse(null);
    }

    public void removeMember(String projectId, String userId) {
        access.requireManager(projectId);
        Project project = access.getProject(projectId);
        if (project.getOwnerId().equals(userId)) {
            throw new BizException("不能移除项目负责人");
        }
        memberMapper.delete(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, projectId)
                .eq(ProjectMember::getUserId, userId));
        auditService.log("REMOVE_MEMBER", "PROJECT", projectId, Map.of("userId", userId));
    }

    private String roleFor(Project project, String uid, boolean admin) {
        if (admin) {
            return "ADMIN";
        }
        if (project.getOwnerId().equals(uid)) {
            return "OWNER";
        }
        ProjectMember member = memberMapper.selectOne(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, project.getId())
                .eq(ProjectMember::getUserId, uid));
        return member == null ? null : member.getProjectRole();
    }

    private ProjectVo toVo(Project project, String ownerName, String role) {
        return new ProjectVo(project.getId(), project.getName(), project.getDescription(),
                project.getOwnerId(), ownerName, project.getStatus(), project.getCreatedAt(),
                project.getUpdatedAt(), role, projectMapper.countMembers(project.getId()));
    }

    private String displayName(SysUser user) {
        return StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername();
    }

    private String normalizeProjectRole(String role) {
        if (!StringUtils.hasText(role)) {
            return "ANNOTATOR";
        }
        String upper = role.trim().toUpperCase();
        if (!List.of("ANNOTATOR", "REVIEWER").contains(upper)) {
            throw new BizException("项目角色只能为 ANNOTATOR 或 REVIEWER");
        }
        return upper;
    }

    private void seedDefaultLabels(String projectId) {
        String schema = "{\"occluded\":{\"title\":\"遮挡\",\"type\":\"enum\",\"values\":[0,1,2],\"default\":0},"
                + "\"truncated\":{\"title\":\"截断\",\"type\":\"enum\",\"values\":[0,1],\"default\":0}}";
        LabelClass traffic = insertLabel(projectId, null, "交通参与者", "Traffic Participants",
                "traffic_participant", "#FF3B30", null, 1, 0);
        LabelClass motor = insertLabel(projectId, traffic, "机动车", "Motor Vehicles",
                "motor_vehicle", null, schema, 2, 0);
        insertLabel(projectId, motor, "轿车", "Car", "car", "#FF3B30", null, 3, 0);
        insertLabel(projectId, motor, "卡车", "Truck", "truck", "#FF9500", null, 3, 1);
        insertLabel(projectId, motor, "公交车", "Bus", "bus", "#AF52DE", null, 3, 2);
        LabelClass nonMotor = insertLabel(projectId, traffic, "非机动车", "Non-motor Vehicles",
                "non_motor_vehicle", null, null, 2, 1);
        insertLabel(projectId, nonMotor, "自行车", "Cyclist", "cyclist", "#007AFF", null, 3, 0);
        LabelClass pedestrian = insertLabel(projectId, traffic, "行人", "Pedestrians",
                "pedestrian_group", null, null, 2, 2);
        insertLabel(projectId, pedestrian, "行人", "Pedestrian", "pedestrian", "#34C759", null, 3, 0);

        LabelClass road = insertLabel(projectId, null, "道路设施", "Road Facilities",
                "road_facility", "#FFCC00", null, 1, 1);
        LabelClass signs = insertLabel(projectId, road, "交通标志", "Traffic Signs",
                "traffic_signs", null, null, 2, 0);
        insertLabel(projectId, signs, "交通标志", "Traffic Sign", "traffic_sign", "#FFCC00", null, 3, 0);
        LabelClass facilities = insertLabel(projectId, road, "交通设施", "Traffic Facilities",
                "traffic_facilities", null, null, 2, 1);
        insertLabel(projectId, facilities, "交通锥", "Traffic Cone", "traffic_cone", "#00C7BE", null, 3, 0);

        LabelClass other = insertLabel(projectId, null, "其他", "Other", "other", "#8E8E93", null, 1, 2);
        LabelClass unknownGroup = insertLabel(projectId, other, "未知", "Unknown", "unknown_group", null, null, 2, 0);
        LabelClass unknown = insertLabel(projectId, unknownGroup, "未知目标", "Unknown Object",
                "unknown", "#8E8E93", null, 3, 0);

        LabelScheme scheme = schemeService.ensureScheme(projectId);
        scheme.setUnknownNodeId(unknown.getId());
        scheme.setVersion(1);
        schemeMapper.updateById(scheme);
    }

    private LabelClass insertLabel(String projectId, LabelClass parent, String name, String englishName,
                                   String code, String color, String attributeSchema, int level, int sortOrder) {
        LabelClass label = new LabelClass();
        label.setProjectId(projectId);
        label.setParentId(parent == null ? null : parent.getId());
        label.setLevel(level);
        label.setCode(code);
        label.setName(name);
        label.setEnglishName(englishName);
        String displayLabel = englishName == null || englishName.isBlank() ? name : name + " " + englishName;
        label.setPath(parent == null ? "/" + code : parent.getPath() + "/" + code);
        label.setDisplayPath(parent == null ? displayLabel : parent.getDisplayPath() + "/" + displayLabel);
        label.setColor(color);
        label.setInheritColor(color == null);
        label.setShapeType("BOX");
        label.setAllowAnnotate(level == 3);
        label.setAttributeSchema(attributeSchema);
        label.setSortOrder(sortOrder);
        label.setEnabled(true);
        labelMapper.insert(label);
        return label;
    }
}
