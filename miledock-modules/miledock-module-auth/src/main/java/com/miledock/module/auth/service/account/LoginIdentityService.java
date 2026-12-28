package com.miledock.module.auth.service.account;

import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.enums.LoginIdentityType;

/** 渠道登录标识的授权绑定和业务身份定位。 */
public interface LoginIdentityService {
    /** 平台统一标识命名空间。 */
    String DEFAULT_SCOPE = "DEFAULT";

    /** 由已完成归属核验的可信业务方授权标识，不向公开登录方开放。 */
    void grantVerified(SubjectKeyDTO key, LoginIdentityType type, String scope, String identifier);

    /** 校验当前策略允许使用该标识类型。 */
    void requireAllowed(LoginPolicyDO policy, LoginIdentityType type);

    /** 从已核验的标识绑定中定位唯一有效的业务身份。 */
    AuthenticatedSubject resolve(LoginPolicyDO policy, LoginIdentityType type, String scope, String identifier);
}
