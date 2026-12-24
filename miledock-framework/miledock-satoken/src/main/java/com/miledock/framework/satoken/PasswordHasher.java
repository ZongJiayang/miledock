package com.miledock.framework.satoken;

import org.springframework.stereotype.Component;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** 使用独立随机盐和 PBKDF2 派生密码，保存迭代次数。 */
@Component
public class PasswordHasher {
    private static final int ITERATIONS = 600000;
    private final SecureRandom random = new SecureRandom();
    private final String dummy = hash(UUID.randomUUID().toString());

    public String hash(String password) {
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        return "pbkdf2-sha256$"
                + ITERATIONS
                + "$"
                + encode(salt)
                + "$"
                + encode(derive(password, salt, ITERATIONS));
    }

    public boolean matches(String raw, String stored) {
        String[] parts = (stored == null ? dummy : stored).split("\\$");
        boolean same =
                MessageDigest.isEqual(
                        derive(
                                raw,
                                Base64.getDecoder().decode(parts[2]),
                                Integer.parseInt(parts[1])),
                        Base64.getDecoder().decode(parts[3]));
        return stored != null && same;
    }

    private String encode(byte[] value) {
        return Base64.getEncoder().encodeToString(value);
    }

    private byte[] derive(String password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec)
                    .getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        } finally {
            spec.clearPassword();
        }
    }
}
