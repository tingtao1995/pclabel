package com.pclabel.annotation;

import com.pclabel.common.BizException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BoxGeometry {
    private BoxGeometry() {
    }

    public static void validate(String type, Map<String, Object> data) {
        if (data == null || data.isEmpty()) {
            throw new BizException("标注数据不能为空");
        }
        if (!"BOX".equalsIgnoreCase(type == null ? "BOX" : type)) {
            return;
        }
        double[] center = vector(data.get("center"), "center");
        double[] size = vector(data.get("size"), "size");
        for (double v : center) {
            requireFinite(v, "center");
        }
        for (double v : size) {
            if (!Double.isFinite(v) || v <= 0) {
                throw new BizException("size 三个分量必须为正数");
            }
        }
        for (String key : List.of("yaw", "pitch", "roll")) {
            Object value = data.get(key);
            if (value != null) {
                double v = number(value, key);
                requireFinite(v, key);
            }
        }
    }

    public static double[] center(Map<String, Object> data) {
        return vector(data.get("center"), "center");
    }

    public static double[] size(Map<String, Object> data) {
        return vector(data.get("size"), "size");
    }

    public static double angle(Map<String, Object> data, String key) {
        Object value = data == null ? null : data.get(key);
        return value == null ? 0 : number(value, key);
    }

    public static Map<String, Object> copy(Map<String, Object> data) {
        Map<String, Object> copy = new LinkedHashMap<>(data);
        Object center = data.get("center");
        if (center instanceof List<?> list) {
            copy.put("center", new ArrayList<>(list));
        }
        Object size = data.get("size");
        if (size instanceof List<?> list) {
            copy.put("size", new ArrayList<>(list));
        }
        Object attributes = data.get("attributes");
        if (attributes instanceof Map<?, ?> map) {
            copy.put("attributes", new LinkedHashMap<>(map));
        }
        return copy;
    }

    public static Map<String, Object> interpolate(Map<String, Object> start, Map<String, Object> end, double t) {
        Map<String, Object> result = copy(start);
        double[] c0 = center(start);
        double[] c1 = center(end);
        double[] s0 = size(start);
        double[] s1 = size(end);
        result.put("center", toList(c0[0] + (c1[0] - c0[0]) * t, c0[1] + (c1[1] - c0[1]) * t,
                c0[2] + (c1[2] - c0[2]) * t));
        result.put("size", toList(s0[0] + (s1[0] - s0[0]) * t, s0[1] + (s1[1] - s0[1]) * t,
                s0[2] + (s1[2] - s0[2]) * t));
        result.put("yaw", angle(start, "yaw") + shortestDelta(angle(start, "yaw"), angle(end, "yaw")) * t);
        result.put("pitch", angle(start, "pitch") + (angle(end, "pitch") - angle(start, "pitch")) * t);
        result.put("roll", angle(start, "roll") + (angle(end, "roll") - angle(start, "roll")) * t);
        return result;
    }

    public static double shortestDelta(double from, double to) {
        double delta = (to - from) % (Math.PI * 2);
        if (delta > Math.PI) {
            delta -= Math.PI * 2;
        }
        if (delta < -Math.PI) {
            delta += Math.PI * 2;
        }
        return delta;
    }

    public static double normalizeAngle(double angle) {
        double result = angle % (Math.PI * 2);
        if (result > Math.PI) {
            result -= Math.PI * 2;
        }
        if (result < -Math.PI) {
            result += Math.PI * 2;
        }
        return result;
    }

    public static List<Double> vectorList(double x, double y, double z) {
        return toList(x, y, z);
    }

    private static List<Double> toList(double x, double y, double z) {
        List<Double> list = new ArrayList<>(3);
        list.add(x);
        list.add(y);
        list.add(z);
        return list;
    }

    private static double[] vector(Object value, String field) {
        if (value instanceof List<?> list) {
            if (list.size() != 3) {
                throw new BizException(field + " 必须是长度为 3 的数组");
            }
            return new double[]{number(list.get(0), field), number(list.get(1), field), number(list.get(2), field)};
        }
        if (value instanceof double[] array && array.length == 3) {
            return array.clone();
        }
        throw new BizException(field + " 必须是长度为 3 的数组");
    }

    private static double number(Object value, String field) {
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        throw new BizException(field + " 必须是数字");
    }

    private static void requireFinite(double value, String field) {
        if (!Double.isFinite(value)) {
            throw new BizException(field + " 包含非法数值");
        }
    }
}
