package com.miledock.domain.account;

/** 平台密码的单向编码与校验。未知账号传入空摘要，仍执行一次等价校验。 */
public interface AccountPasswords {
    String hash(String password);
    boolean matches(String password, String storedHash);
}
