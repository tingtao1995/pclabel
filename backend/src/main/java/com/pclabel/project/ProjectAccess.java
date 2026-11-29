package com.pclabel.project;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pclabel.common.BizException;
import com.pclabel.common.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProjectAccess {
    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper memberMapper;

    public Project getProject(String projectId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null || Boolean.TRUE.equals(project.getDeleted())) {
            throw BizException.notFound("项目");
        }
        return project;
    }

    public String roleOf(String projectId, String userId) {
        Project project = getProject(projectId);
        if (project.getOwnerId().equals(userId)) {
            return "OWNER";
        }
        ProjectMember member = memberMapper.selectOne(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, projectId)
                .eq(ProjectMember::getUserId, userId));
        return member == null ? null : member.getProjectRole();
    }

    public String currentRole(String projectId) {
        if (SecurityUtils.isAdmin()) {
            getProject(projectId);
            return "ADMIN";
        }
        return roleOf(projectId, SecurityUtils.currentUserId());
    }

    public void requireMember(String projectId) {
        if (currentRole(projectId) == null) {
            throw BizException.forbidden("不是该项目成员");
        }
    }

    public void requireManager(String projectId) {
        String role = currentRole(projectId);
        if (!"ADMIN".equals(role) && !"OWNER".equals(role)) {
            throw BizException.forbidden("仅项目负责人可执行该操作");
        }
    }

    public void requireAnnotator(String projectId) {
        String role = currentRole(projectId);
        if (!"ADMIN".equals(role) && !"OWNER".equals(role) && !"ANNOTATOR".equals(role)) {
            throw BizException.forbidden("仅标注员可执行该操作");
        }
    }

    public boolean isMember(String projectId) {
        return currentRole(projectId) != null;
    }

    public boolean isManager(String projectId) {
        String role = currentRole(projectId);
        return "ADMIN".equals(role) || "OWNER".equals(role);
    }
}
