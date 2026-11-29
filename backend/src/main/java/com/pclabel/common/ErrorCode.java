package com.pclabel.common;

public final class ErrorCode {
    public static final int PARAM = 40000;
    public static final int UNAUTHORIZED = 40100;
    public static final int FORBIDDEN = 40300;
    public static final int NOT_FOUND = 40400;
    public static final int CONFLICT = 40900;
    public static final int VALIDATION = 42200;
    public static final int LOCKED = 42300;
    public static final int INTERNAL = 50000;

    private ErrorCode() {
    }
}
