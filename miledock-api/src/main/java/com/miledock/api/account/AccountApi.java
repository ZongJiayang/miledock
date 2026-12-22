package com.miledock.api.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 平台账号的 HTTP 协议。写入资料时没有账号 ID、登录名和状态等可越权字段。 */
public final class AccountApi {
    private AccountApi() {}

    /** 注册入参。入口限制原始长度，领域层按 Unicode 码点执行实际业务校验。 */
    public record Registration(@NotBlank @Size(max = 32) String username,
                               @NotBlank @Size(max = 256) String password,
                               @NotBlank @Size(max = 128) String displayName) {
        @Override public String toString() { return "Registration[已隐藏]"; }
    }

    /** 仅用于校验本地密码，不允许在日志中展开口令。 */
    public record Login(@NotBlank @Size(max = 32) String username, @NotBlank @Size(max = 256) String password) {
        @Override public String toString() { return "Login[已隐藏]"; }
    }

    /** 个人资料允许变更的字段。 */
    public record Update(@NotBlank @Size(max = 128) String displayName) {}

    /** 仅供平台本人使用的资料，不向接入应用开放全局身份。 */
    public record Profile(String id, String username, String displayName) {}
}
