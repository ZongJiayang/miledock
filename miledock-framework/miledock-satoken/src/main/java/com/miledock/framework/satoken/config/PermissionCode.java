package com.miledock.framework.satoken.config;

import java.util.regex.Pattern;

/** 字面权限标识格式，排除 Sa-Token 通配符。 */
public final class PermissionCode {
    public static final String FORMAT = "[a-z][a-z0-9-]*:[a-z][a-z0-9-]*:[a-z][a-z0-9-]*";
    private static final Pattern PATTERN = Pattern.compile(FORMAT);

    private PermissionCode() {}

    public static boolean isValid(String code) {
        return code != null && code.length() <= 128 && PATTERN.matcher(code).matches();
    }
}
