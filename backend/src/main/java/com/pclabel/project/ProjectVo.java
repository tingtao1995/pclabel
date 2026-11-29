package com.pclabel.project;

public record ProjectVo(String id, String name, String description, String ownerId, String ownerName,
                        Integer status, String createdAt, String updatedAt, String role,
                        long memberCount) {
}
