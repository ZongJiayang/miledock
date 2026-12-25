package com.miledock.module.auth.service.auth.oauth;

import com.miledock.module.auth.dal.redis.LoginChallengeDAO;
import com.miledock.module.auth.service.account.LoginIdentityService;
import com.miledock.module.auth.service.auth.AppSessionService;
import com.miledock.module.auth.service.auth.LoginStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 为每个第三方渠道注册独立的登录策略实例。 */
@Configuration(proxyBeanMethods = false)
public class OAuthLoginConfiguration {
    @Bean
    LoginStrategy larkLoginStrategy(AppSessionService sessions, LarkOAuthProvider provider,
                                    LoginIdentityService identities, LoginChallengeDAO challenges) {
        return new ThirdPartyLoginStrategy(sessions, provider, identities, challenges);
    }

    @Bean
    LoginStrategy tujiLoginStrategy(AppSessionService sessions, TujiOAuthProvider provider,
                                    LoginIdentityService identities, LoginChallengeDAO challenges) {
        return new ThirdPartyLoginStrategy(sessions, provider, identities, challenges);
    }
}
