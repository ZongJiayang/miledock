package com.miledock.module.auth.api.account;

import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;

/** 供可信服务端调用的账号与身份入口。调用方须先验证业务归属和复用授权。 */
public interface AccountApi {
    /** 按业务身份幂等开户。仅可信的原账号关联可作为复用依据。 */
    AccountSubjectDTO openSubject(SubjectKeyDTO key, Long trustedAccountId);

    /** 关闭已有身份并递增身份会话版本，保留关联。 */
    void closeSubject(SubjectKeyDTO key);

    /** 永久解除已有身份，最后一条关联解除时注销账号。 */
    void unbindSubject(SubjectKeyDTO key);

    /** 查询当前关联，找不到时返回空。 */
    AccountSubjectDTO findSubject(SubjectKeyDTO key);

    /** 校验已签发会话的账号及身份状态和版本。 */
    boolean allowsSession(long accountSubjectId, long accountVersion, long subjectVersion);
}
