package com.pclabel.project;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@TableName("label_class")
public class LabelClass {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String projectId;
    private String parentId;
    private Integer level;
    private String code;
    private String name;
    private String englishName;
    private String path;
    private String displayPath;
    private String color;
    private Boolean inheritColor;
    private String icon;
    private String shapeType;
    private Boolean allowAnnotate;
    private String attributeSchema;
    private String geometrySchema;
    private String exportName;
    private String hotkey;
    private String description;
    private Integer sortOrder;
    private Boolean enabled;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updatedAt;

    @TableField(exist = false)
    private Boolean annotatable;
    @TableField(exist = false)
    private Boolean effectiveEnabled;
    @TableField(exist = false)
    private String resolvedColor;
    @TableField(exist = false)
    private Map<String, Object> resolvedAttributeSchema;
    @TableField(exist = false)
    private List<LabelClass> children;
}
