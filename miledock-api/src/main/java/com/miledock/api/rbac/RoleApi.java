package com.miledock.api.rbac;

import jakarta.validation.constraints.*;
import java.util.Set;

/** 角色管理接口的请求与响应协议。 */
public final class RoleApi {
    private RoleApi() {}

    /** 角色摘要，kind 为 SYSTEM 或 BUSINESS。 */
    public record Summary(String code, String name, String kind, boolean enabled) {}
    /** 创建业务角色，只接受大写字母开头的稳定编码。 */
    public record Create(@NotNull @Pattern(regexp = "[A-Z][A-Z0-9_]{0,63}") String code,
                         @NotBlank @Size(max = 80) String name) {}
    /** 全量替换权限；空集合表示移除全部授权。 */
    public record Grants(@NotNull @Size(max = 256) Set<@NotBlank @Size(max = 80) String> permissions) {}
    /** 显式传递启用状态，避免漏传时误停用角色。 */
    public record State(@NotNull Boolean enabled) {}
}
