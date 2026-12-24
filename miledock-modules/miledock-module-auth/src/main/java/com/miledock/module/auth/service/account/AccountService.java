package com.miledock.module.auth.service.account;

import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.enums.AccountSecurityStatus;

import java.time.OffsetDateTime;

/** 统一账号生命周期及身份级会话校验。 */
public interface AccountService {
    /** 幂等开通或恢复业务身份，可信关联可复用有效账号。 */
    AccountSubjectDTO openSubject(SubjectKeyDTO key, Long trustedAccountId);

    /** 关闭并保留当前业务身份。 */
    void closeSubject(SubjectKeyDTO key);

    /** 永久解除当前业务身份，按剩余关联清理账号及认证材料。 */
    void unbindSubject(SubjectKeyDTO key);

    /** 查询尚未解除的业务身份。 */
    AccountSubjectDTO findSubject(SubjectKeyDTO key);

    /** 检查会话版本和当前的账号、业务身份安全状态。 */
    boolean allowsSession(long subjectId, long accountVersion, long subjectVersion);

    /** 供可信安全管理流程更新冻结及临时锁定，状态变化时撤销账号会话。 */
    void updateSecurity(long accountId, AccountSecurityStatus status, OffsetDateTime lockedUntil);
}
