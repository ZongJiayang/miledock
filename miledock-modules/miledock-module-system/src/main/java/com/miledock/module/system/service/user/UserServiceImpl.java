package com.miledock.module.system.service.user;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_400;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_409;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.common.model.CurrentUser;
import com.miledock.framework.common.page.PageResult;
import com.miledock.module.system.controller.admin.user.vo.UserCreateReqVO;
import com.miledock.module.system.controller.admin.user.vo.UserDeleteReqVO;
import com.miledock.module.system.controller.admin.user.vo.UserPageReqVO;
import com.miledock.module.system.controller.admin.user.vo.UserRespVO;
import com.miledock.module.system.controller.admin.user.vo.UserStatusReqVO;
import com.miledock.module.system.controller.admin.user.vo.UserUpdateReqVO;
import com.miledock.module.system.dal.dataobject.SysRoleDO;
import com.miledock.module.system.dal.dataobject.SysUserDO;
import com.miledock.module.system.dal.dataobject.SysUserRoleDO;
import com.miledock.module.system.dal.mapper.SysRoleMapper;
import com.miledock.module.system.dal.mapper.SysUserMapper;
import com.miledock.module.system.dal.mapper.SysUserRoleMapper;
import com.miledock.module.user.api.role.RoleCodes;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 系统用户资料维护。逻辑删除通过 MyBatis-Plus @TableLogic 完成。 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {
    private final SysUserMapper users;
    private final SysUserRoleMapper userRoles;
    private final SysRoleMapper roles;
    private final CurrentUser currentUser;

    @Override
    @Transactional
    public Long create(UserCreateReqVO request) {
        String code = trim(request.getCode());
        String name = trim(request.getName());
        if (code == null || name == null) {
            throw exception(HTTP_400);
        }
        // 统一账号必须已由 auth 侧创建，禁止在 RBAC 层伪造账号。
        if (!users.accountExists(request.getAccountId())) {
            throw exception(HTTP_400);
        }
        boolean exists = users.selectCount(Wrappers.<SysUserDO>lambdaQuery()
                .and(w -> w.eq(SysUserDO::getCode, code).or().eq(SysUserDO::getAccountId, request.getAccountId()))) > 0;
        if (exists) {
            throw exception(HTTP_409);
        }
        SysUserDO user = new SysUserDO();
        user.setAccountId(request.getAccountId());
        user.setCode(code);
        user.setName(name);
        user.setAvatar(blankToNull(request.getAvatar()));
        user.setRemark(blankToNull(request.getRemark()));
        user.setStatus(CommonStatusEnum.ENABLED);
        users.insert(user);
        return user.getId();
    }

    @Override
    @Transactional
    public void update(UserUpdateReqVO request) {
        SysUserDO user = require(users.lockById(request.getId()));
        String name = trim(request.getName());
        if (name == null) {
            throw exception(HTTP_400);
        }
        user.setName(name);
        user.setAvatar(blankToNull(request.getAvatar()));
        user.setRemark(blankToNull(request.getRemark()));
        users.updateById(user);
    }

    @Override
    @Transactional
    public void delete(UserDeleteReqVO request) {
        SysUserDO user = require(users.lockById(request.getId()));
        lockSuperAdminRole();
        if (user.getStatus() == CommonStatusEnum.ENABLED && users.countEnabledSuperAdmins() <= 1
                && isSuperAdmin(user.getId())) {
            throw exception(HTTP_400);
        }
        userRoles.deleteAllByUserId(user.getId(), currentUser.id());
        users.deleteById(user.getId());
    }

    @Override
    @Transactional
    public void updateStatus(UserStatusReqVO request) {
        SysUserDO user = require(users.lockById(request.getId()));
        if (request.getStatus() == CommonStatusEnum.DISABLED && user.getStatus() == CommonStatusEnum.ENABLED) {
            lockSuperAdminRole();
            if (users.countEnabledSuperAdmins() <= 1 && isSuperAdmin(user.getId())) {
                throw exception(HTTP_400);
            }
        }
        user.setStatus(request.getStatus());
        users.updateById(user);
    }

    @Override
    public UserRespVO get(Long id) {
        return toResp(require(users.selectById(id)));
    }

    @Override
    public PageResult<UserRespVO> page(UserPageReqVO request) {
        Page<SysUserDO> page = users.selectPage(new Page<>(request.getPageNo(), request.getPageSize()),
                Wrappers.<SysUserDO>lambdaQuery()
                        .like(request.getCode() != null && !request.getCode().isBlank(), SysUserDO::getCode,
                                request.getCode() == null ? null : request.getCode().strip())
                        .like(request.getName() != null && !request.getName().isBlank(), SysUserDO::getName,
                                request.getName() == null ? null : request.getName().strip())
                        .eq(request.getStatus() != null, SysUserDO::getStatus, request.getStatus())
                        .orderByDesc(SysUserDO::getId));
        return new PageResult<>(page.getRecords().stream().map(this::toResp).toList(), page.getTotal());
    }

    private boolean isSuperAdmin(Long userId) {
        List<SysUserRoleDO> links = userRoles.selectList(Wrappers.<SysUserRoleDO>lambdaQuery()
                .eq(SysUserRoleDO::getUserId, userId));
        for (SysUserRoleDO link : links) {
            SysRoleDO role = roles.selectById(link.getRoleId());
            if (role != null && RoleCodes.SUPER_ADMIN.equals(role.getCode())
                    && role.getStatus() == CommonStatusEnum.ENABLED) {
                return true;
            }
        }
        return false;
    }

    private void lockSuperAdminRole() {
        // 角色行锁串行化最后一名超级管理员的移除检查。
        roles.lockByCode(RoleCodes.SUPER_ADMIN);
    }

    private SysUserDO require(SysUserDO user) {
        if (user == null) {
            throw exception(HTTP_404);
        }
        return user;
    }

    private UserRespVO toResp(SysUserDO user) {
        return new UserRespVO(user.getId(), user.getAccountId(), user.getCode(), user.getName(), user.getAvatar(),
                user.getStatus(), user.getRemark(), user.getCreateTime(), user.getUpdateTime());
    }

    private String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String blankToNull(String value) {
        return trim(value);
    }
}
