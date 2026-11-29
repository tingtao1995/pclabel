package com.pclabel.dataset;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("dataset")
public class Dataset {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String projectId;
    private String name;
    private String type;
    private String description;
    private Boolean deleted;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
}
