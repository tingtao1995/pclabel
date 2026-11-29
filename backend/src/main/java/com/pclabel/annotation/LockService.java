package com.pclabel.annotation;

import com.pclabel.common.BizException;
import com.pclabel.common.ErrorCode;
import com.pclabel.common.SecurityUtils;
import com.pclabel.common.TimeUtil;
import com.pclabel.dataset.SequenceContext;
import com.pclabel.dataset.SequenceService;
import com.pclabel.file.PointCloudFile;
import com.pclabel.file.PointCloudFileMapper;
import com.pclabel.project.ProjectAccess;
import com.pclabel.user.SysUser;
import com.pclabel.user.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LockService {
    public static final String TYPE_FILE = "FILE";
    public static final String TYPE_SEQUENCE = "SEQUENCE";

    private final EditLockMapper lockMapper;
    private final SysUserMapper userMapper;
    private final PointCloudFileMapper fileMapper;
    private final SequenceService sequenceService;
    private final ProjectAccess access;

    public LockVo acquireFile(String fileId) {
        PointCloudFile file = requireFile(fileId);
        return acquire(TYPE_FILE, fileId, file.getProjectId());
    }

    public void releaseFile(String fileId) {
        PointCloudFile file = requireFile(fileId);
        release(TYPE_FILE, fileId, file.getProjectId());
    }

    public LockVo currentFile(String fileId) {
        PointCloudFile file = requireFile(fileId);
        access.requireMember(file.getProjectId());
        return current(TYPE_FILE, fileId);
    }

    public LockVo acquireSequence(String sequenceId) {
        SequenceContext ctx = sequenceService.requireSequence(sequenceId);
        return acquire(TYPE_SEQUENCE, sequenceId, ctx.projectId());
    }

    public void releaseSequence(String sequenceId) {
        SequenceContext ctx = sequenceService.requireSequence(sequenceId);
        release(TYPE_SEQUENCE, sequenceId, ctx.projectId());
    }

    public LockVo currentSequence(String sequenceId) {
        SequenceContext ctx = sequenceService.requireSequence(sequenceId);
        access.requireMember(ctx.projectId());
        return current(TYPE_SEQUENCE, sequenceId);
    }

    private PointCloudFile requireFile(String fileId) {
        PointCloudFile file = fileMapper.selectById(fileId);
        if (file == null || Boolean.TRUE.equals(file.getDeleted())) {
            throw BizException.notFound("文件");
        }
        access.requireMember(file.getProjectId());
        return file;
    }

    public LockVo acquire(String type, String resourceId, String projectId) {
        access.requireAnnotator(projectId);
        String userId = SecurityUtils.currentUserId();
        EditLock existing = lockMapper.find(type, resourceId);
        if (existing != null && !isExpired(existing) && !existing.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.LOCKED,
                    "当前资源已被 " + displayName(existing.getUserId()) + " 锁定");
        }
        String expireAt = TimeUtil.afterMinutes(2);
        lockMapper.upsert(type, resourceId, userId, expireAt);
        return new LockVo(type, resourceId, userId, displayName(userId), expireAt);
    }

    public void release(String type, String resourceId, String projectId) {
        access.requireAnnotator(projectId);
        EditLock existing = lockMapper.find(type, resourceId);
        if (existing == null) {
            return;
        }
        String userId = SecurityUtils.currentUserId();
        if (!existing.getUserId().equals(userId) && !SecurityUtils.isAdmin() && !access.isManager(projectId)) {
            throw BizException.forbidden("无法释放他人的编辑锁");
        }
        lockMapper.delete(type, resourceId);
    }

    public void assertUnlocked(String type, String resourceId) {
        if (resourceId == null) {
            return;
        }
        EditLock existing = lockMapper.find(type, resourceId);
        if (existing == null || isExpired(existing)) {
            return;
        }
        if (!existing.getUserId().equals(SecurityUtils.currentUserId())) {
            throw new BizException(ErrorCode.LOCKED,
                    "当前资源已被 " + displayName(existing.getUserId()) + " 锁定");
        }
    }

    public LockVo current(String type, String resourceId) {
        EditLock existing = lockMapper.find(type, resourceId);
        if (existing == null || isExpired(existing)) {
            return null;
        }
        return new LockVo(type, resourceId, existing.getUserId(), displayName(existing.getUserId()),
                existing.getExpireAt());
    }

    private boolean isExpired(EditLock lock) {
        return lock.getExpireAt() == null || lock.getExpireAt().compareTo(TimeUtil.now()) <= 0;
    }

    private String displayName(String userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            return "用户" + userId;
        }
        return user.getNickname() == null || user.getNickname().isBlank() ? user.getUsername() : user.getNickname();
    }
}
