package com.pclabel.common;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

@Component
public class MetaHandler implements MetaObjectHandler {
    @Override
    public void insertFill(MetaObject metaObject) {
        String now = TimeUtil.now();
        this.strictInsertFill(metaObject, "createdAt", String.class, now);
        this.strictInsertFill(metaObject, "updatedAt", String.class, now);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        this.strictUpdateFill(metaObject, "updatedAt", String.class, TimeUtil.now());
    }
}
