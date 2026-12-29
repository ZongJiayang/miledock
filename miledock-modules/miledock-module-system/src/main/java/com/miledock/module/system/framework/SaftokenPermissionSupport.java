package com.miledock.module.system.framework;

import com.miledock.module.user.api.role.RoleCodes;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Predicate;

/** Sa-Token 角色与权限解析的统一过滤。 */
public final class SaftokenPermissionSupport {
    private SaftokenPermissionSupport() {}
    public static java.util.List<String> clean(Collection<String> values, Predicate<String> valid) {
        Set<String> result = new LinkedHashSet<>();
        if (values != null) {
            for (String value : values) {
                if (value != null) {
                    String trimmed = value.strip();
                    if (!trimmed.isEmpty() && valid.test(trimmed)) result.add(trimmed);
                }
            }
        }
        return java.util.List.copyOf(result);
    }
    public static boolean isBuiltinRole(String code) {
        return RoleCodes.SUPER_ADMIN.equals(code) || RoleCodes.ADMIN.equals(code) || RoleCodes.USER.equals(code);
    }
}
