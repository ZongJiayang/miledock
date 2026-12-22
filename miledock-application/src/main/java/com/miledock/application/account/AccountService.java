package com.miledock.application.account;

import com.miledock.domain.account.Account;
import com.miledock.domain.account.AccountPasswords;
import com.miledock.domain.account.AccountRepository;
import com.miledock.domain.account.AccountSessions;
import com.miledock.types.exception.BusinessException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 编排平台账号与会话。所有本人操作均从会话解析账号，绝不接受客户端指定的目标 ID。 */
@Service
public class AccountService {
    private final AccountRepository accounts;
    private final AccountPasswords passwords;
    private final AccountSessions sessions;

    /** 向入口返回的资料快照，明确排除密码、状态与内部版本。 */
    public record Profile(String id, String username, String displayName) {
        /**
         * 从已校验的账号提取公开字段，无事务和状态变化。
         * @param account 当前账号
         * @return 可展示的本人资料
         */
        static Profile from(Account account) {
            return new Profile(account.id(), account.username(), account.displayName());
        }
    }

    /** 仅供入口分发会话凭据，响应正文只允许序列化 profile。 */
    public record SignedIn(Profile profile, AccountSessions.Ticket ticket) {}

    /**
     * 注入平台账号用例需要的独立存储和密码能力。
     * @param accounts 平台账号仓储
     * @param passwords 口令编码与校验器
     * @param sessions 平台会话存储
     */
    public AccountService(AccountRepository accounts, AccountPasswords passwords, AccountSessions sessions) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.sessions = sessions;
    }

    /**
     * 在同一个数据库事务中创建账号和本地凭证，重名时回滚账号，不自动登录。
     * @param username 期望的登录名，按小写判重
     * @param password 本地登录密码
     * @param displayName 初始显示名
     * @return 新账号资料
     * @throws BusinessException 账号信息不合法或用户名已存在
     */
    @Transactional
    public Profile register(String username, String password, String displayName) {
        Account account = Account.register(username, password, displayName);
        String hash = passwords.hash(password);
        accounts.insertAccount(account);
        if (accounts.insertPassword(account.id(), account.username(), hash) != 1) {
            throw new BusinessException("USERNAME_EXISTS", "用户名已存在");
        }
        return Profile.from(account);
    }

    /**
     * 校验登录凭据及账号状态后签发独立会话。只读数据库，不在密码校验和 Redis 写入期间保持事务。
     * @param username 用户提交的登录名
     * @param password 用户提交的原始密码
     * @return 本人资料及新会话凭据
     * @throws BusinessException 登录名格式不合法、凭据不匹配或账号已停用
     */
    public SignedIn login(String username, String password) {
        var credential = accounts.findCredential(Account.normalizeUsername(username)).orElse(null);
        if (!passwords.matches(password, credential == null ? null : credential.passwordHash()) || credential == null) {
            throw invalidCredentials();
        }
        Account account = accounts.findById(credential.accountId())
            .filter(a -> a.status() == Account.Status.ACTIVE).orElseThrow(AccountService::invalidCredentials);
        return new SignedIn(Profile.from(account), sessions.issue(account));
    }

    /**
     * 用当前设备会话查询最新资料和写请求校验值，不续期、不修改数据库。
     * @param token 当前设备的会话令牌
     * @return 本人资料及绑定当前设备的凭据
     * @throws BusinessException 未登录、会话失效或账号停用
     */
    public SignedIn current(String token) {
        var session = requireSession(token);
        return new SignedIn(Profile.from(load(session)), new AccountSessions.Ticket(token, session.csrfToken()));
    }

    /**
     * 校验会话与防伪值，在事务内只更新本人显示名，保留其他设备的登录状态。
     * @param token 当前设备会话令牌
     * @param csrf 当前写请求的防伪值
     * @param displayName 新的显示名
     * @return 更新后的本人资料
     * @throws BusinessException 会话失效、防伪校验失败或显示名不合法
     */
    @Transactional
    public Profile update(String token, String csrf, String displayName) {
        Account changed = load(requireWriteSession(token, csrf)).rename(displayName);
        if (accounts.updateDisplayName(changed) != 1) throw unauthenticated();
        return Profile.from(changed);
    }

    /**
     * 校验防伪值并撤销当前 Redis 会话，无数据库事务，不影响其他设备。
     * @param token 待撤销的当前会话令牌
     * @param csrf 当前写请求的防伪值
     * @throws BusinessException 会话不存在或防伪校验失败
     */
    public void logout(String token, String csrf) {
        requireWriteSession(token, csrf);
        sessions.revoke(token);
    }

    /**
     * 读取尚未到期的会话，不修改其有效期。
     * @param token 客户端携带的会话令牌，可能为空
     * @return 登录时保存的会话快照
     * @throws BusinessException 会话缺失、过期或已退出
     */
    private AccountSessions.Session requireSession(String token) {
        return sessions.find(token).orElseThrow(AccountService::unauthenticated);
    }

    /**
     * 在修改资料或退出前验证写请求绑定到当前会话，无状态变化。
     * @param token 当前会话令牌
     * @param csrf 请求头提供的防伪值
     * @return 通过校验的会话快照
     * @throws BusinessException 会话无效或防伪值缺失、不匹配
     */
    private AccountSessions.Session requireWriteSession(String token, String csrf) {
        var session = requireSession(token);
        if (csrf == null || !MessageDigest.isEqual(session.csrfToken().getBytes(StandardCharsets.UTF_8),
                csrf.getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessException("INVALID_CSRF", "请刷新页面后重试");
        }
        return session;
    }

    /**
     * 在当前调用的事务上下文中检查账号状态和会话版本，停用或版本变更后拒绝旧会话。
     * @param session 已查到的当前会话
     * @return 允许继续访问的账号
     * @throws BusinessException 账号不存在、停用或会话版本过旧
     */
    private Account load(AccountSessions.Session session) {
        return accounts.findById(session.accountId()).filter(a -> a.accepts(session.version()))
            .orElseThrow(AccountService::unauthenticated);
    }

    /**
     * 统一登录失败原因，避免对外区分账号不存在、停用与密码错误。
     * @return 携带 INVALID_CREDENTIALS 的业务异常
     */
    private static BusinessException invalidCredentials() {
        return new BusinessException("INVALID_CREDENTIALS", "账号或密码错误");
    }

    /**
     * 为所有失效会话生成相同的未登录错误。
     * @return 携带 UNAUTHENTICATED 的业务异常
     */
    private static BusinessException unauthenticated() {
        return new BusinessException("UNAUTHENTICATED", "请先登录");
    }
}
