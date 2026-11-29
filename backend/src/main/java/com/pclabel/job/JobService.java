package com.pclabel.job;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pclabel.common.BizException;
import com.pclabel.common.TimeUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class JobService {
    private final AsyncJobMapper mapper;

    public AsyncJob create(String type, String bizType, String bizId, String createdBy) {
        AsyncJob job = new AsyncJob();
        job.setType(type);
        job.setBizType(bizType);
        job.setBizId(bizId);
        job.setStatus("PENDING");
        job.setProgress(0);
        job.setCreatedBy(createdBy);
        mapper.insert(job);
        return job;
    }

    public void update(String jobId, String status, int progress, String message) {
        AsyncJob job = mapper.selectById(jobId);
        if (job == null) {
            return;
        }
        job.setStatus(status);
        job.setProgress(progress);
        job.setMessage(message);
        if ("SUCCESS".equals(status) || "FAILED".equals(status)) {
            job.setFinishedAt(TimeUtil.now());
        }
        mapper.updateById(job);
    }

    public void success(String jobId, String message, String resultPath) {
        AsyncJob job = mapper.selectById(jobId);
        if (job == null) {
            return;
        }
        job.setStatus("SUCCESS");
        job.setProgress(100);
        job.setMessage(message);
        job.setResultPath(resultPath);
        job.setFinishedAt(TimeUtil.now());
        mapper.updateById(job);
    }

    public void fail(String jobId, String message) {
        AsyncJob job = mapper.selectById(jobId);
        if (job == null) {
            return;
        }
        job.setStatus("FAILED");
        job.setMessage(message);
        job.setFinishedAt(TimeUtil.now());
        mapper.updateById(job);
    }

    public AsyncJob get(String jobId) {
        AsyncJob job = mapper.selectById(jobId);
        if (job == null) {
            throw BizException.notFound("任务");
        }
        return job;
    }

    public AsyncJob latest(String bizType, String bizId) {
        return mapper.selectOne(new LambdaQueryWrapper<AsyncJob>()
                .eq(AsyncJob::getBizType, bizType)
                .eq(AsyncJob::getBizId, bizId)
                .orderByDesc(AsyncJob::getCreatedAt)
                .last("LIMIT 1"));
    }
}
