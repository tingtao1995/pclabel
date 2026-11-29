package com.pclabel.annotation;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pclabel.audit.AuditService;
import com.pclabel.audit.SysAuditLog;
import com.pclabel.audit.SysAuditLogMapper;
import com.pclabel.common.BizException;
import com.pclabel.common.PageResult;
import com.pclabel.common.SecurityUtils;
import com.pclabel.common.TimeUtil;
import com.pclabel.dataset.SequenceContext;
import com.pclabel.dataset.SequenceService;
import com.pclabel.file.FrameRange;
import com.pclabel.file.PointCloudFile;
import com.pclabel.file.PointCloudFileMapper;
import com.pclabel.project.ProjectAccess;
import com.pclabel.user.SysUser;
import com.pclabel.user.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class TaskService {
    private static final Set<String> TASK_STATUSES = Set.of("CREATED", "IN_PROGRESS", "SUBMITTED",
            "APPROVED", "REJECTED");
    private static final Set<String> OPEN_STATUSES = Set.of("CREATED", "IN_PROGRESS", "SUBMITTED", "REJECTED");

    private final TaskMapper taskMapper;
    private final ReviewRecordMapper reviewMapper;
    private final AnnotationMapper annotationMapper;
    private final AnnotationHistoryMapper historyMapper;
    private final PointCloudFileMapper fileMapper;
    private final SequenceService sequenceService;
    private final ProjectAccess access;
    private final SysUserMapper userMapper;
    private final AuditService auditService;
    private final SysAuditLogMapper auditLogMapper;
    private final ObjectMapper objectMapper;

    public PageResult<TaskVo> list(String projectId, String status, String assigneeId, String reviewerId,
                                   int page, int size) {
        String userId = null;
        if (projectId != null) {
            access.requireMember(projectId);
        } else {
            userId = SecurityUtils.currentUserId();
        }
        if (StringUtils.hasText(status) && !TASK_STATUSES.contains(status.trim().toUpperCase())) {
            throw new BizException("不支持的任务状态: " + status);
        }
        Page<TaskVo> result = taskMapper.pageTasks(new Page<>(Math.max(1, page),
                        Math.max(1, Math.min(size, 200))), projectId, userId, assigneeId, reviewerId,
                StringUtils.hasText(status) ? status.trim().toUpperCase() : null);
        return PageResult.of(result.getTotal(), result.getRecords());
    }

    public TaskVo get(String taskId) {
        AnnotationTask task = requireTask(taskId);
        requireTaskAccess(task);
        return taskMapper.findVo(taskId);
    }

    @Transactional
    public List<TaskVo> batchCreate(TaskBatchRequest req) {
        access.requireManager(req.projectId());
        validateParticipant(req.assigneeId(), req.projectId());
        validateParticipant(req.reviewerId(), req.projectId());
        List<String> createdIds = new ArrayList<>();

        if (req.fileIds() != null && !req.fileIds().isEmpty()) {
            Set<String> uniqueFiles = new LinkedHashSet<>(req.fileIds());
            for (String fileId : uniqueFiles) {
                PointCloudFile file = fileMapper.selectById(fileId);
                if (file == null || Boolean.TRUE.equals(file.getDeleted())) {
                    throw BizException.notFound("文件 " + fileId);
                }
                if (!file.getProjectId().equals(req.projectId())) {
                    throw new BizException("文件 " + fileId + " 不属于该项目");
                }
                if (hasOpenFileTask(fileId)) {
                    continue;
                }
                AnnotationTask task = baseTask(req);
                task.setFileId(fileId);
                task.setSequenceId(file.getSequenceId());
                task.setFrameStart(file.getFrameIndex());
                task.setFrameEnd(file.getFrameIndex());
                taskMapper.insert(task);
                createdIds.add(task.getId());
            }
        } else if (req.sequenceId() != null) {
            SequenceContext ctx = sequenceService.requireSequence(req.sequenceId());
            if (!ctx.projectId().equals(req.projectId())) {
                throw new BizException("序列不属于该项目");
            }
            if (hasOpenSequenceTask(req.sequenceId(), req.frameStart(), req.frameEnd())) {
                throw BizException.conflict("该序列已有未完成的任务");
            }
            FrameRange range = fileMapper.frameRange(req.sequenceId());
            int start = req.frameStart() != null ? req.frameStart()
                    : (range.minFrame() != null ? range.minFrame()
                    : (ctx.sequence().getStartFrameIndex() == null ? 0 : ctx.sequence().getStartFrameIndex()));
            int end = req.frameEnd() != null ? req.frameEnd()
                    : (range.maxFrame() != null ? range.maxFrame() : start);
            if (start < 0 || end < start) {
                throw new BizException("帧区间无效");
            }
            AnnotationTask task = baseTask(req);
            task.setSequenceId(req.sequenceId());
            task.setFrameStart(start);
            task.setFrameEnd(end);
            taskMapper.insert(task);
            createdIds.add(task.getId());
        } else {
            throw new BizException("请指定文件或序列");
        }
        for (String id : createdIds) {
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("projectId", req.projectId());
            detail.put("assigneeId", req.assigneeId());
            detail.put("reviewerId", req.reviewerId());
            auditService.log("CREATE", "TASK", id, detail);
        }
        return createdIds.stream().map(taskMapper::findVo).toList();
    }

    public TaskVo update(String taskId, TaskUpdateRequest req) {
        AnnotationTask task = requireTask(taskId);
        access.requireManager(task.getProjectId());
        Map<String, String> names = new HashMap<>();
        List<String> changes = new ArrayList<>();
        boolean reassigned = false;
        if (req.assigneeId() != null && !req.assigneeId().equals(task.getAssigneeId())) {
            validateParticipant(req.assigneeId(), task.getProjectId());
            changes.add("标注员 " + displayNameOrNone(task.getAssigneeId(), names) + " → "
                    + displayNameOrNone(req.assigneeId(), names));
            task.setAssigneeId(req.assigneeId());
            reassigned = true;
        }
        if (req.reviewerId() != null) {
            String reviewerId = req.reviewerId().isBlank() ? null : req.reviewerId();
            if (!Objects.equals(reviewerId, task.getReviewerId())) {
                validateParticipant(reviewerId, task.getProjectId());
                changes.add("审核员 " + displayNameOrNone(task.getReviewerId(), names) + " → "
                        + displayNameOrNone(reviewerId, names));
                task.setReviewerId(reviewerId);
            }
        }
        if (req.priority() != null && !req.priority().equals(task.getPriority())) {
            changes.add("优先级 " + task.getPriority() + " → " + req.priority());
            task.setPriority(req.priority());
        }
        if (req.instruction() != null && !req.instruction().equals(task.getInstruction())) {
            changes.add("说明已更新");
            task.setInstruction(req.instruction());
        }
        if (req.dueAt() != null) {
            String dueAt = req.dueAt().isBlank() ? null : req.dueAt();
            if (!Objects.equals(dueAt, task.getDueAt())) {
                changes.add("截止时间 " + (task.getDueAt() == null ? "无" : task.getDueAt()) + " → "
                        + (dueAt == null ? "无" : dueAt));
                task.setDueAt(dueAt);
            }
        }
        if (reassigned) {
            if (!"CREATED".equals(task.getStatus())) {
                changes.add("任务状态重置为待领取");
            }
            task.setStatus("CREATED");
            task.setSubmittedAt(null);
            task.setReviewedAt(null);
        }
        // updateById 忽略 null 字段，清空审核员/截止时间需显式 set
        taskMapper.update(null, new LambdaUpdateWrapper<AnnotationTask>()
                .eq(AnnotationTask::getId, taskId)
                .set(AnnotationTask::getAssigneeId, task.getAssigneeId())
                .set(AnnotationTask::getReviewerId, task.getReviewerId())
                .set(AnnotationTask::getPriority, task.getPriority())
                .set(AnnotationTask::getInstruction, task.getInstruction())
                .set(AnnotationTask::getDueAt, task.getDueAt())
                .set(AnnotationTask::getStatus, task.getStatus())
                .set(AnnotationTask::getSubmittedAt, task.getSubmittedAt())
                .set(AnnotationTask::getReviewedAt, task.getReviewedAt()));
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("summary", changes.isEmpty() ? "任务信息已更新" : String.join("；", changes));
        auditService.log("UPDATE", "TASK", taskId, detail);
        return taskMapper.findVo(taskId);
    }

    public TaskVo claim(String taskId) {
        AnnotationTask task = requireTask(taskId);
        access.requireAnnotator(task.getProjectId());
        String userId = SecurityUtils.currentUserId();
        if (task.getAssigneeId() != null && !task.getAssigneeId().equals(userId)) {
            throw BizException.forbidden("任务已分配给其他标注员");
        }
        if (!OPEN_STATUSES.contains(task.getStatus()) || "SUBMITTED".equals(task.getStatus())) {
            throw BizException.conflict("当前任务状态不可认领");
        }
        task.setAssigneeId(userId);
        task.setStatus("IN_PROGRESS");
        taskMapper.updateById(task);
        auditService.log("CLAIM", "TASK", taskId, null);
        return taskMapper.findVo(taskId);
    }

    public TaskVo submit(String taskId) {
        AnnotationTask task = requireTask(taskId);
        access.requireAnnotator(task.getProjectId());
        if (!isAssigneeOrManager(task)) {
            throw BizException.forbidden("仅任务标注员可提交");
        }
        if (!OPEN_STATUSES.contains(task.getStatus()) || "SUBMITTED".equals(task.getStatus())) {
            throw BizException.conflict("当前任务状态不可提交");
        }
        Map<String, Object> summary = submissionSummary(task);
        task.setSubmittedAt(TimeUtil.now());
        if (task.getReviewerId() == null) {
            task.setStatus("APPROVED");
            task.setReviewedAt(TimeUtil.now());
            summary.put("review", "SKIPPED");
        } else {
            task.setStatus("SUBMITTED");
        }
        taskMapper.updateById(task);
        auditService.log("SUBMIT", "TASK", taskId, summary);
        return taskMapper.findVo(taskId);
    }

    public TaskVo review(String taskId, ReviewRequest req) {
        AnnotationTask task = requireTask(taskId);
        requireTaskAccess(task);
        String userId = SecurityUtils.currentUserId();
        if (!isReviewerOrManager(task)) {
            throw BizException.forbidden("仅任务审核员可审核");
        }
        if (!"SUBMITTED".equals(task.getStatus())) {
            throw BizException.conflict("仅已提交的任务可以审核");
        }
        String result = req.result().trim().toUpperCase();
        if (!"APPROVED".equals(result) && !"REJECTED".equals(result)) {
            throw new BizException("审核结果只能为 APPROVED 或 REJECTED");
        }
        task.setStatus(result);
        task.setReviewedAt(TimeUtil.now());
        taskMapper.updateById(task);

        ReviewRecord record = new ReviewRecord();
        record.setTaskId(taskId);
        record.setReviewerId(userId);
        record.setResult(result);
        record.setComment(req.comment());
        if (req.detail() != null) {
            try {
                record.setDetail(objectMapper.writeValueAsString(req.detail()));
            } catch (Exception ignored) {
            }
        }
        reviewMapper.insert(record);
        auditService.log("REVIEW", "TASK", taskId, Map.of("result", result));
        return taskMapper.findVo(taskId);
    }

    public List<ReviewRecord> records(String taskId) {
        AnnotationTask task = requireTask(taskId);
        requireTaskAccess(task);
        return reviewMapper.selectList(new LambdaQueryWrapper<ReviewRecord>()
                .eq(ReviewRecord::getTaskId, taskId)
                .orderByDesc(ReviewRecord::getCreatedAt));
    }

    public List<TaskEventVo> timeline(String taskId) {
        AnnotationTask task = requireTask(taskId);
        requireTaskAccess(task);
        Map<String, String> names = new HashMap<>();
        List<TaskEventVo> events = new ArrayList<>();

        events.add(new TaskEventVo("PUBLISH", displayName(task.getCreatedBy(), names),
                publishDetail(task, names), null, task.getCreatedAt()));

        for (SysAuditLog entry : auditLogMapper.listByTarget("TASK", taskId)) {
            String action = entry.getAction();
            String actor = displayName(entry.getUserId(), names);
            switch (action) {
                case "CLAIM" -> events.add(new TaskEventVo("CLAIM", actor, "领取任务，进入进行中",
                        null, entry.getCreatedAt()));
                case "SUBMIT" -> events.add(new TaskEventVo("SUBMIT", actor, submitDetail(entry.getDetail()),
                        null, entry.getCreatedAt()));
                case "UPDATE" -> events.add(new TaskEventVo("UPDATE", actor, updateDetail(entry.getDetail()),
                        null, entry.getCreatedAt()));
                default -> {
                }
            }
        }

        for (ReviewRecord record : reviewMapper.selectList(new LambdaQueryWrapper<ReviewRecord>()
                .eq(ReviewRecord::getTaskId, taskId)
                .orderByAsc(ReviewRecord::getCreatedAt))) {
            String detail = "APPROVED".equals(record.getResult()) ? "审核通过" : "审核驳回";
            if (StringUtils.hasText(record.getComment())) {
                detail += "：" + record.getComment();
            }
            events.add(new TaskEventVo("REVIEW", displayName(record.getReviewerId(), names), detail,
                    record.getResult(), record.getCreatedAt()));
        }

        TaskEventVo annotationEvent = annotationActivity(task, names);
        if (annotationEvent != null) {
            events.add(annotationEvent);
        }

        events.sort(Comparator.comparing(TaskEventVo::createdAt,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return events;
    }

    private TaskEventVo annotationActivity(AnnotationTask task, Map<String, String> names) {
        if (task.getAssigneeId() == null || task.getCreatedAt() == null) {
            return null;
        }
        List<AnnotationHistory> activity = historyMapper.listTaskActivity(task.getFileId(), task.getSequenceId(),
                task.getFrameStart(), task.getFrameEnd(), task.getAssigneeId(), task.getCreatedAt());
        if (activity.isEmpty()) {
            return null;
        }
        int created = 0;
        int updated = 0;
        int deleted = 0;
        for (AnnotationHistory entry : activity) {
            switch (entry.getAction()) {
                case "CREATE" -> created++;
                case "UPDATE" -> updated++;
                case "DELETE" -> deleted++;
                default -> {
                }
            }
        }
        List<String> parts = new ArrayList<>();
        if (created > 0) {
            parts.add("新增 " + created + " 条");
        }
        if (updated > 0) {
            parts.add("修改 " + updated + " 次");
        }
        if (deleted > 0) {
            parts.add("删除 " + deleted + " 条");
        }
        if (parts.isEmpty()) {
            return null;
        }
        String latest = activity.get(activity.size() - 1).getCreatedAt();
        return new TaskEventVo("ANNOTATE", displayName(task.getAssigneeId(), names),
                String.join(" · ", parts), null, latest);
    }

    private String publishDetail(AnnotationTask task, Map<String, String> names) {
        StringBuilder detail = new StringBuilder("任务已发布");
        String assignee = displayName(task.getAssigneeId(), names);
        if (assignee != null) {
            detail.append("，标注员 ").append(assignee);
        }
        if (task.getReviewerId() == null) {
            detail.append("，未指定审核员（提交后自动通过）");
        } else {
            detail.append("，审核员 ").append(displayName(task.getReviewerId(), names));
        }
        return detail.toString();
    }

    private String submitDetail(String json) {
        long annotations = 0;
        boolean skipped = false;
        if (StringUtils.hasText(json)) {
            try {
                JsonNode node = objectMapper.readTree(json);
                annotations = node.path("annotations").asLong(0);
                skipped = "SKIPPED".equals(node.path("review").asText());
            } catch (Exception ignored) {
            }
        }
        String detail = "提交任务，共 " + annotations + " 条标注";
        return skipped ? detail + "，未指定审核员，已自动通过" : detail;
    }

    private String updateDetail(String json) {
        if (StringUtils.hasText(json)) {
            try {
                String summary = objectMapper.readTree(json).path("summary").asText();
                if (StringUtils.hasText(summary)) {
                    return summary;
                }
            } catch (Exception ignored) {
            }
        }
        return "任务信息已更新";
    }

    private String displayNameOrNone(String userId, Map<String, String> names) {
        String name = displayName(userId, names);
        return name == null ? "无" : name;
    }

    private String displayName(String userId, Map<String, String> names) {
        if (userId == null) {
            return null;
        }
        return names.computeIfAbsent(userId, id -> {
            SysUser user = userMapper.selectById(id);
            if (user == null) {
                return id;
            }
            return StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername();
        });
    }

    private AnnotationTask baseTask(TaskBatchRequest req) {
        AnnotationTask task = new AnnotationTask();
        task.setProjectId(req.projectId());
        task.setAssigneeId(req.assigneeId());
        task.setReviewerId(req.reviewerId());
        task.setStatus("CREATED");
        task.setPriority(req.priority() == null ? 0 : req.priority());
        task.setInstruction(req.instruction());
        task.setDueAt(StringUtils.hasText(req.dueAt()) ? req.dueAt() : null);
        task.setCreatedBy(SecurityUtils.currentUserId());
        return task;
    }

    private boolean hasOpenFileTask(String fileId) {
        return taskMapper.selectCount(new LambdaQueryWrapper<AnnotationTask>()
                .eq(AnnotationTask::getFileId, fileId)
                .in(AnnotationTask::getStatus, OPEN_STATUSES)) > 0;
    }

    private boolean hasOpenSequenceTask(String sequenceId, Integer start, Integer end) {
        LambdaQueryWrapper<AnnotationTask> query = new LambdaQueryWrapper<AnnotationTask>()
                .eq(AnnotationTask::getSequenceId, sequenceId)
                .in(AnnotationTask::getStatus, OPEN_STATUSES);
        if (start != null) {
            query.eq(AnnotationTask::getFrameStart, start);
        }
        if (end != null) {
            query.eq(AnnotationTask::getFrameEnd, end);
        }
        return taskMapper.selectCount(query) > 0;
    }

    private void validateParticipant(String userId, String projectId) {
        if (userId == null) {
            return;
        }
        SysUser user = userMapper.selectById(userId);
        if (user == null || Boolean.FALSE.equals(user.getEnabled())) {
            throw new BizException("指定的用户不存在或已停用");
        }
        if (access.roleOf(projectId, userId) == null) {
            throw new BizException("用户 " + user.getUsername() + " 不是项目成员");
        }
    }

    private AnnotationTask requireTask(String taskId) {
        AnnotationTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw BizException.notFound("任务");
        }
        return task;
    }

    private void requireTaskAccess(AnnotationTask task) {
        String userId = SecurityUtils.currentUserId();
        if (!access.isMember(task.getProjectId()) && !userId.equals(task.getAssigneeId())
                && !userId.equals(task.getReviewerId())) {
            throw BizException.forbidden("无权查看该任务");
        }
    }

    private boolean isAssigneeOrManager(AnnotationTask task) {
        return SecurityUtils.currentUserId().equals(task.getAssigneeId())
                || access.isManager(task.getProjectId());
    }

    private boolean isReviewerOrManager(AnnotationTask task) {
        return SecurityUtils.currentUserId().equals(task.getReviewerId())
                || access.isManager(task.getProjectId());
    }

    private Map<String, Object> submissionSummary(AnnotationTask task) {
        Map<String, Object> summary = new LinkedHashMap<>();
        if (task.getFileId() != null) {
            summary.put("fileId", task.getFileId());
            summary.put("annotations", annotationMapper.selectCount(new LambdaQueryWrapper<Annotation>()
                    .eq(Annotation::getFileId, task.getFileId())
                    .eq(Annotation::getDeleted, false)));
        } else {
            LambdaQueryWrapper<Annotation> query = new LambdaQueryWrapper<Annotation>()
                    .eq(Annotation::getSequenceId, task.getSequenceId())
                    .eq(Annotation::getDeleted, false);
            if (task.getFrameStart() != null) {
                query.ge(Annotation::getFrameIndex, task.getFrameStart());
            }
            if (task.getFrameEnd() != null) {
                query.le(Annotation::getFrameIndex, task.getFrameEnd());
            }
            summary.put("sequenceId", task.getSequenceId());
            summary.put("annotations", annotationMapper.selectCount(query));
        }
        return summary;
    }
}
