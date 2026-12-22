package com.miledock.domain.account;

import java.util.Optional;

/** 账号与口令身份的存储契约，两次写入由注册用例保证原子性。 */
public interface AccountRepository {
    void insertAccount(Account account);
    int insertPassword(String accountId, String username, String passwordHash);
    Optional<Credential> findCredential(String username);
    Optional<Account> findById(String accountId);
    int updateDisplayName(Account account);

    /**
     * 仅登录校验可加载的本地凭证。
     * @param accountId 所属平台账号的 UUID 字符串
     * @param passwordHash 带盐的密码哈希，禁止进入接口响应和日志
     */
    record Credential(String accountId, String passwordHash) {
        @Override public String toString() { return "Credential[已隐藏]"; }
    }
}
