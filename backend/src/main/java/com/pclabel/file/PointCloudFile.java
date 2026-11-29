package com.pclabel.file;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("point_cloud_file")
public class PointCloudFile {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String projectId;
    private String datasetId;
    private String name;
    private String originalName;
    private String format;
    private String sequenceId;
    private Integer frameIndex;
    private Long sizeBytes;
    private String md5;
    private Long pointCount;
    private Boolean hasRgb;
    private Boolean hasIntensity;
    private Boolean hasClassification;
    private String bbox;
    private String rawPath;
    private String potreePath;
    private String thumbnailPath;
    private String status;
    private String errorMsg;
    private String uploadedBy;
    private Boolean deleted;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updatedAt;
}
