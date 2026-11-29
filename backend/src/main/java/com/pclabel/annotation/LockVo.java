package com.pclabel.annotation;

public record LockVo(String resourceType, String resourceId, String userId, String username, String expireAt) {
}
