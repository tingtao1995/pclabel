package com.pclabel.project;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("label_scheme")
public class LabelScheme {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String projectId;
    private String name;
    private Integer version;
    private String level1Name;
    private String level2Name;
    private String level3Name;
    private Boolean leafOnly;
    private Boolean requireFullDepth;
    private Boolean allowEarlyLeaf;
    private Boolean unknownEnabled;
    private String unknownNodeId;
    private String geometryCheck;
    private Integer maxNodes;
    private Boolean lockSchemeWhenTaskActive;
    private Boolean defaultAttributesRequired;
    private String updatedBy;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updatedAt;
}
