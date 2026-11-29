package com.pclabel.annotation;

import lombok.Data;

@Data
public class EditLock {
    private String resourceType;
    private String resourceId;
    private String userId;
    private String expireAt;
    private String updatedAt;
}
