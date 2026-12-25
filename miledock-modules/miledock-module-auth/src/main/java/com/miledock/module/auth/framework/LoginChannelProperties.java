package com.miledock.module.auth.framework;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 通过服务端配置注入渠道地址、回调地址和凭据。 */
@Component
@ConfigurationProperties("miledock.auth.channels")
@Getter
@Setter
public class LoginChannelProperties {
    /** 验证码投递服务配置。 */
    private Otp otp = new Otp();
    /** 飞书应用配置。 */
    private Provider lark = new Provider();
    /** 兔迹应用配置。 */
    private Provider tuji = new Provider();

    /** 短信或邮箱投递与验证码摘要配置。 */
    @Getter
    @Setter
    public static class Otp {
        /** 投递服务的 HTTPS 地址。 */
        private String deliveryUrl;
        /** 调用投递服务的 Bearer 凭据。 */
        private String deliveryToken;
        /** 用于计算验证码摘要的独立密钥。 */
        private String digestKey;
    }

    /** 授权码模式使用的服务端应用配置。 */
    @Getter
    @Setter
    public static class Provider {
        /** 第三方应用的客户端 ID。 */
        private String clientId;
        /** 第三方应用密钥。 */
        private String clientSecret;
        /** 预先登记的 OAuth 回调地址。 */
        private String redirectUri;
        /** 兔迹授权页模板，飞书使用固定的官方端点。 */
        private String authorizationUrl;
        /** 兔迹换票地址，飞书使用固定的官方端点。 */
        private String tokenUrl;
    }
}
