package com.miledock.api.auth;

/** 管理员登录成功后获得的令牌，后续请求通过 miledock-token 请求头携带。 */
public record LoginResponse(String token) {}
