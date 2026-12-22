package com.miledock.domain.account;

import java.time.Duration;
import java.util.Optional;

/** 平台会话按设备独立签发和撤销，后台令牌不属于此会话空间。 */
public interface AccountSessions {
    /** 会话从签发起固定有效八小时，读取不会续期。 */
    Duration LIFETIME = Duration.ofHours(8);

    Ticket issue(Account account);
    Optional<Session> find(String token);
    void revoke(String token);

    /**
     * 登录时交给客户端的凭据，两个随机值分别通过 Cookie 和响应头传递。
     * @param token 仅限 HttpOnly Cookie 的不透明会话令牌
     * @param csrfToken 绑定当前会话的写请求校验值
     */
    record Ticket(String token, String csrfToken) {
        @Override public String toString() { return "Ticket[已隐藏]"; }
    }

    /**
     * 服务器保存的登录快照，不包含可变的个人资料。
     * @param accountId 平台账号 UUID 字符串
     * @param version 签发时的账号会话版本，必须与账号当前版本一致
     * @param csrfToken 当前设备写请求须携带的随机校验值
     */
    record Session(String accountId, long version, String csrfToken) {
        @Override public String toString() { return "Session[已隐藏]"; }
    }
}
