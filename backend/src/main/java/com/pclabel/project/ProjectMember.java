package com.pclabel.project;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("project_member")
public class ProjectMember {
    private String projectId;
    private String userId;
    private String projectRole;
    private String createdAt;
}
