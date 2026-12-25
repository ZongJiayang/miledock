package com.miledock.module.auth.framework;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;

/** 第三方认证与投递的 HTTP 客户端，限制请求时间且禁止跟随跳转。 */
@Component
public class LoginChannelHttp {
    private final RestClient client;

    public LoginChannelHttp() {
        HttpClient transport = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(transport);
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().requestFactory(factory).build();
    }

    /** 获取可复用的渠道 HTTP 客户端。 */
    public RestClient client() {
        return client;
    }

    /** 只接受服务端配置的 HTTPS 目标，禁止将权限材料发送到明文地址。 */
    public static URI httpsUri(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("缺少渠道地址");
        }
        URI uri = URI.create(value);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("渠道地址应使用 HTTPS");
        }
        return uri;
    }
}
