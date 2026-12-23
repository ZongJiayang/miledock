package com.miledock.module.user.service.user;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.*;
import static com.miledock.framework.common.util.ServiceExceptionUtil.*;
import static com.miledock.module.user.enums.ErrorCodeConstants.*;

import cn.dev33.satoken.stp.StpUtil;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.satoken.context.LoginContext;
import com.miledock.module.user.api.user.UserChanging;
import com.miledock.module.user.api.user.dto.UserCreateReqDTO;
import com.miledock.module.user.api.user.dto.UserRespDTO;
import com.miledock.module.user.controller.admin.user.vo.UserCreateReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserPageReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserResetReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserRespVO;
import com.miledock.module.user.controller.admin.user.vo.UserStatusReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserUpdateReqVO;
import com.miledock.module.user.controller.client.profile.vo.PasswordUpdateReqVO;
import com.miledock.module.user.controller.client.profile.vo.ProfileRespVO;
import com.miledock.module.user.controller.client.profile.vo.ProfileUpdateReqVO;
import com.miledock.module.user.convert.user.UserConvert;
import com.miledock.module.user.dal.dataobject.AccountDO;
import com.miledock.module.user.dal.dataobject.UserDO;
import com.miledock.module.user.dal.dataobject.UserProfileDO;
import com.miledock.module.user.dal.mapper.AccountMapper;
import com.miledock.module.user.dal.mapper.UserMapper;
import com.miledock.module.user.dal.mapper.UserProfileMapper;
import com.miledock.module.user.framework.PasswordHasher;

import lombok.RequiredArgsConstructor;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.UUID;

/** 用户与账号管理实现。 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {
    private static final String USERNAME = "USERNAME";
    private final UserMapper users;
    private final AccountMapper accounts;
    private final UserProfileMapper profiles;
    private final LoginContext context;
    private final PasswordHasher hasher;
    private final UserConvert convert;
    private final ApplicationEventPublisher events;

    @Override
    public PageResult<UserRespVO> page(UserPageReqVO q) {
        var page =
                users.search(
                        new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(
                                q.getPageNo(), q.getPageSize()),
                        q);
        return new PageResult<>(page.getRecords(), page.getTotal());
    }

    @Override
    public UserRespVO get(long id) {
        var user = users.details(id);
        require(user != null, HTTP_404);
        return user;
    }

    @Override
    public UserRespDTO getUser(long id) {
        return convert.dto(get(id));
    }

    @Override
    public long countEnabled(Collection<Long> ids) {
        return ids.isEmpty()
                ? 0
                : users.selectCount(
                        Wrappers.<UserDO>lambdaQuery()
                                .in(UserDO::getId, ids)
                                .eq(UserDO::getStatus, CommonStatusEnum.ENABLED));
    }

    @Transactional
    @Override
    public Long register(UserCreateReqDTO req) {
        return create(
                new UserCreateReqVO(req.username(), req.password(), req.nickname(), null, null));
    }

    /** 同步创建身份、登录凭据和一对一资料。 */
    @Transactional
    @Override
    public Long create(UserCreateReqVO req) {
        require(find(req.username()) == null, DUPLICATE);
        var user = new UserDO();
        user.setCode(UUID.randomUUID().toString());
        user.setNickname(req.nickname());
        user.setAvatar(req.avatar());
        user.setRemark(req.remark());
        user.setStatus(CommonStatusEnum.ENABLED);
        users.insert(user);
        var account = new AccountDO();
        account.setAccountType(USERNAME);
        account.setUserId(user.getId());
        account.setIdentifier(req.username());
        account.setCredential(hasher.hash(req.password()));
        account.setVerified(true);
        account.setStatus(CommonStatusEnum.ENABLED);
        accounts.insert(account);
        var profile = new UserProfileDO();
        profile.setUserId(user.getId());
        profiles.insert(profile);
        return user.getId();
    }

    private AccountDO find(String username) {
        return accounts.selectOne(
                Wrappers.<AccountDO>lambdaQuery()
                        .eq(AccountDO::getAccountType, USERNAME)
                        .eq(AccountDO::getIdentifier, username));
    }

    private AccountDO byUser(long id) {
        return accounts.selectOne(
                Wrappers.<AccountDO>lambdaQuery()
                        .eq(AccountDO::getAccountType, USERNAME)
                        .eq(AccountDO::getUserId, id));
    }

    /** 复核密码版本，锁定用户直至认证事务完成，防止重置密码与签发会话交错。 */
    @Transactional
    @Override
    public Long authenticate(String username, String password, String ip) {
        var a = find(username);
        if (!hasher.matches(password, a == null ? null : a.getCredential()) || a == null)
            return null;
        Long id = users.lock(a.getUserId());
        if (id == null) return null;
        var current = byUser(id);
        var user = users.selectById(id);
        if (current == null
                || !current.getCredential().equals(a.getCredential())
                || current.getStatus() != CommonStatusEnum.ENABLED
                || user.getStatus() != CommonStatusEnum.ENABLED) return null;
        user.setLastLoginIp(ip);
        user.setLastLoginTime(OffsetDateTime.now());
        users.updateById(user);
        return id;
    }

    private UserDO locked(long id) {
        require(users.lock(id) != null, HTTP_404);
        return users.selectById(id);
    }

    @Transactional
    @Override
    public void update(UserUpdateReqVO req) {
        var user = locked(req.id());
        user.setNickname(req.nickname());
        user.setAvatar(req.avatar());
        user.setRemark(req.remark());
        users.updateById(user);
    }

    @Transactional
    @Override
    public void delete(long id) {
        events.publishEvent(new UserChanging(id, true));
        locked(id);
        accounts.delete(Wrappers.<AccountDO>lambdaQuery().eq(AccountDO::getUserId, id));
        profiles.delete(Wrappers.<UserProfileDO>lambdaQuery().eq(UserProfileDO::getUserId, id));
        users.deleteById(id);
        StpUtil.kickout(id);
    }

    @Transactional
    @Override
    public void status(UserStatusReqVO req) {
        boolean disable = req.status() == CommonStatusEnum.DISABLED;
        if (disable) events.publishEvent(new UserChanging(req.id(), false));
        var user = locked(req.id());
        user.setStatus(req.status());
        users.updateById(user);
        if (disable) StpUtil.kickout(req.id());
    }

    @Transactional
    @Override
    public void reset(UserResetReqVO req) {
        locked(req.id());
        change(byUser(req.id()), req.password());
    }

    private void change(AccountDO account, String raw) {
        account.setCredential(hasher.hash(raw));
        accounts.updateById(account);
        StpUtil.kickout(account.getUserId());
    }

    @Override
    public ProfileRespVO profile() {
        return convert.profile(get(context.requiredId()));
    }

    @Transactional
    @Override
    public void edit(ProfileUpdateReqVO req) {
        long id = context.requiredId();
        var user = locked(id);
        user.setNickname(req.nickname());
        user.setAvatar(req.avatar());
        users.updateById(user);
        var profile =
                profiles.selectOne(
                        Wrappers.<UserProfileDO>lambdaQuery().eq(UserProfileDO::getUserId, id));
        profile.setGender(req.gender());
        profile.setBirthday(req.birthday());
        profile.setIntroduction(req.introduction());
        profile.setWebsite(req.website());
        profiles.updateById(profile);
    }

    @Transactional
    @Override
    public void password(PasswordUpdateReqVO req) {
        long id = context.requiredId();
        locked(id);
        var a = byUser(id);
        require(hasher.matches(req.oldPassword(), a.getCredential()), BAD_PASSWORD);
        change(a, req.newPassword());
    }
}
