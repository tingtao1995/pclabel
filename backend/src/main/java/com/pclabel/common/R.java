package com.pclabel.common;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class R<T> {
    private int code;
    private String message;
    private T data;
    private String traceId;

    public static <T> R<T> ok(T data) {
        return new R<>(0, "ok", data, trace());
    }

    public static R<Void> ok() {
        return ok(null);
    }

    public static <T> R<T> fail(int code, String message) {
        return new R<>(code, message, null, trace());
    }

    public static <T> R<T> fail(int code, String message, T data) {
        return new R<>(code, message, data, trace());
    }

    private static String trace() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
