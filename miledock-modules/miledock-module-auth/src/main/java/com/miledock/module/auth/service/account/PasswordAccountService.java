package com.miledock.module.auth.service.account;

import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.enums.LoginIdentityType;

/** Auth 自有密码认证，调用方须执行业务归属、密码重置授权和登录限流。 */
public interface PasswordAccountService {
    /** 将已核验归属的用户名授权给已有业务身份。 */
    void grantUsername(SubjectKeyDTO key, String username);

    /** 创建或更换账号级密码，成功后撤销该账号的会话。 */
    void replacePassword(long accountId, String password);

    /** 平台用户名注册：服务端哈希密码后调用 md_register 原子建号，返回平台用户主键。 */
    long registerPlatformUser(String username, String password, String displayName);

    /** 验证指定业务身份、用户名和密码，失败统一返回空。 */
    AccountSubjectDTO authenticate(SubjectKeyDTO key, String username, String password);

    /** 按服务端策略范围验密，业务身份必须能唯一确定。 */
    AuthenticatedSubject authenticateForLogin(String source, String scope, String type,
                                              LoginIdentityType identityType, String username, String password);
}
