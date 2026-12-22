package com.miledock.infrastructure.account;

import com.miledock.domain.account.AccountPasswords;
import java.util.UUID;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/** 本地凭证使用 Argon2id，随机盐 16 字节、输出 32 字节、内存 19 MiB、两轮迭代。 */
@Component
public class Argon2AccountPasswords implements AccountPasswords {
    private final Argon2PasswordEncoder encoder = new Argon2PasswordEncoder(16, 32, 1, 19456, 2);
    // 未注册账号也执行哈希校验，避免通过快速返回区分用户名是否存在。
    private final String dummy = encoder.encode(UUID.randomUUID().toString());

    @Override
    public String hash(String password) {
        return encoder.encode(password);
    }

    @Override
    public boolean matches(String password, String storedHash) {
        return encoder.matches(password, storedHash == null ? dummy : storedHash) && storedHash != null;
    }
}
