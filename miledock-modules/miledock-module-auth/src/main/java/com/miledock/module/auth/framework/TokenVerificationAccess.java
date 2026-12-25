package com.miledock.module.auth.framework;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** 验证受信网关调用验票接口的服务凭据。 */
@Component
public class TokenVerificationAccess {
    public static final String SERVICE_TOKEN_HEADER = "miledock-service-token";

    private final byte[] expected;

    public TokenVerificationAccess(@Value("${miledock.auth.verify-service-token:}") String configuredToken) {
        this.expected = configuredToken.getBytes(StandardCharsets.UTF_8);
    }

    /** 校验独立的服务凭据，未配置时拒绝开放接口调用。 */
    public void check(String serviceToken) {
        if (expected.length == 0 || serviceToken == null
                || !MessageDigest.isEqual(expected, serviceToken.getBytes(StandardCharsets.UTF_8))) {
            throw exception(HTTP_403);
        }
    }
}
