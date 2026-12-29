package com.miledock.module.system.service.permission;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_400;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_409;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.common.model.CurrentUser;
import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.satoken.config.PermissionCode;
import com.miledock.module.system.controller.admin.permission.vo.*;
import com.miledock.module.system.dal.dataobject.SysPermissionDO;
import com.miledock.module.system.dal.dataobject.SysRoleDO;
import com.miledock.module.system.dal.dataobject.SysRolePermissionDO;
import com.miledock.module.system.dal.dataobject.SysUserDO;
import com.miledock.module.system.dal.dataobject.SysUserRoleDO;
import com.miledock.module.system.dal.mapper.SysPermissionMapper;
import com.miledock.module.system.dal.mapper.SysRoleMapper;
import com.miledock.module.system.dal.mapper.SysRolePermissionMapper;
import com.miledock.module.system.dal.mapper.SysUserMapper;
import com.miledock.module.system.dal.mapper.SysUserRoleMapper;
import com.miledock.module.system.framework.SaftokenPermissionSupport;
import com.miledock.module.user.api.role.RoleCodes;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** 权限定义维护与整体替换授权分配。授权变更提交后下一次检查直查数据库，不写缓存。 */
@Service
@RequiredArgsConstructor
public class PermissionServiceImpl implements PermissionService {
    private final SysPermissionMapper permissions;
    private final SysRoleMapper roles;
    private final SysUserMapper users;
    private final SysUserRoleMapper userRoles;
    private final SysRolePermissionMapper rolePermissions;
    private final CurrentUser currentUser;

    @Override
    @Transactional
    public Long create(PermissionCreateReqVO request) {
        String code = validCode(request.getCode());
        String name = requireTrim(request.getName());
        if (countByCode(code, null) > 0) {
            throw exception(HTTP_409);
        }
        SysPermissionDO permission = new SysPermissionDO();
        permission.setCode(code);
        permission.setName(name);
        permission.setRemark(blankToNull(request.getRemark()));
        permission.setStatus(CommonStatusEnum.ENABLED);
        permissions.insert(permission);
        return permission.getId();
    }

    @Override
    @Transactional
    public void update(PermissionUpdateReqVO request) {
        SysPermissionDO permission = require(permissions.lockById(request.getId()));
        String code = validCode(request.getCode());
        String name = requireTrim(request.getName());
        if (!code.equals(permission.getCode()) && countByCode(code, permission.getId()) > 0) {
            throw exception(HTTP_409);
        }
        permission.setCode(code);
        permission.setName(name);
        permission.setRemark(blankToNull(request.getRemark()));
        permissions.updateById(permission);
    }

    @Override
    @Transactional
    public void delete(PermissionDeleteReqVO request) {
        SysPermissionDO permission = require(permissions.lockById(request.getId()));
        rolePermissions.deleteAllByPermissionId(permission.getId(), currentUser.id());
        permissions.deleteById(permission.getId());
    }

    @Override
    @Transactional
    public void updateStatus(PermissionStatusReqVO request) {
        SysPermissionDO permission = require(permissions.lockById(request.getId()));
        permission.setStatus(request.getStatus());
        permissions.updateById(permission);
    }

    @Override
    public PermissionRespVO get(Long id) {
        return toResp(require(permissions.selectById(id)));
    }

    @Override
    public PageResult<PermissionRespVO> page(PermissionPageReqVO request) {
        Page<SysPermissionDO> page = permissions.selectPage(new Page<>(request.getPageNo(), request.getPageSize()),
                Wrappers.<SysPermissionDO>lambdaQuery()
                        .like(request.getCode() != null && !request.getCode().isBlank(), SysPermissionDO::getCode,
                                request.getCode() == null ? null : request.getCode().strip())
                        .like(request.getName() != null && !request.getName().isBlank(), SysPermissionDO::getName,
                                request.getName() == null ? null : request.getName().strip())
                        .eq(request.getStatus() != null, SysPermissionDO::getStatus, request.getStatus())
                        .orderByDesc(SysPermissionDO::getId));
        return new PageResult<>(page.getRecords().stream().map(this::toResp).toList(), page.getTotal());
    }

    @Override
    public List<Long> listUserRoleIds(Long userId) {
        requireUser(userId);
        List<SysUserRoleDO> links = userRoles.selectList(Wrappers.<SysUserRoleDO>lambdaQuery()
                .eq(SysUserRoleDO::getUserId, userId).orderByAsc(SysUserRoleDO::getId));
        List<Long> result = new ArrayList<>();
        for (SysUserRoleDO link : links) {
            result.add(link.getRoleId());
        }
        return result;
    }

    @Override
    @Transactional
    public void assignUserRole(UserRoleAssignReqVO request) {
        SysUserDO lockedUser = users.lockById(request.getUserId());
        if (lockedUser == null) {
            throw exception(HTTP_404);
        }
        SysUserDO user = lockedUser;
        List<Long> roleIds = distinct(request.getRoleIds());
        // 先锁超级管理员角色行，串行化最后一名有效超级管理员的移除检查。
        SysRoleDO superAdmin = roles.lockByCode(RoleCodes.SUPER_ADMIN);
        boolean removingLastSuperAdmin = superAdmin != null
                && isSuperAdmin(user.getId())
                && !roleIds.contains(superAdmin.getId())
                && user.getStatus() == CommonStatusEnum.ENABLED
                && users.countEnabledSuperAdmins() <= 1;
        if (removingLastSuperAdmin) {
            throw exception(HTTP_400);
        }
        for (Long roleId : roleIds) {
            if (roles.selectById(roleId) == null) {
                throw exception(HTTP_400);
            }
        }
        Long actor = currentUser.id();
        userRoles.deleteAllByUserId(user.getId(), actor);
        if (!roleIds.isEmpty()) {
            userRoles.insertAll(user.getId(), roleIds, actor);
        }
    }

    @Override
    public List<Long> listRolePermissionIds(Long roleId) {
        requireRole(roleId);
        List<SysRolePermissionDO> links = rolePermissions.selectList(Wrappers.<SysRolePermissionDO>lambdaQuery()
                .eq(SysRolePermissionDO::getRoleId, roleId).orderByAsc(SysRolePermissionDO::getId));
        List<Long> result = new ArrayList<>();
        for (SysRolePermissionDO link : links) {
            result.add(link.getPermissionId());
        }
        return result;
    }

    @Override
    @Transactional
    public void assignRolePermission(RolePermissionAssignReqVO request) {
        SysRoleDO lockedRole = roles.lockById(request.getRoleId());
        if (lockedRole == null) {
            throw exception(HTTP_404);
        }
        SysRoleDO role = lockedRole;
        // 内置超级管理员的权限集合不可改写，避免锁死平台。
        if (RoleCodes.SUPER_ADMIN.equals(role.getCode())) {
            throw exception(HTTP_400);
        }
        List<Long> permissionIds = distinct(request.getPermissionIds());
        for (Long permissionId : permissionIds) {
            if (permissions.selectById(permissionId) == null) {
                throw exception(HTTP_400);
            }
        }
        Long actor = currentUser.id();
        rolePermissions.deleteAllByRoleId(role.getId(), actor);
        if (!permissionIds.isEmpty()) {
            rolePermissions.insertAll(role.getId(), permissionIds, actor);
        }
    }

    @Override
    public UserPermissionRespVO getUserPermissions(Long userId) {
        requireUser(userId);
        return new UserPermissionRespVO(userId, listRoleCodesByUserId(userId), listPermissionCodesByUserId(userId));
    }

    @Override
    public List<String> listRoleCodesByUserId(Long userId) {
        return SaftokenPermissionSupport.clean(permissions.listRoleCodesByUserId(userId), code -> true);
    }

    @Override
    public List<String> listPermissionCodesByUserId(Long userId) {
        return SaftokenPermissionSupport.clean(permissions.listPermissionCodesByUserId(userId), PermissionCode::isValid);
    }

    @Override
    public List<String> listRoleCodesByAccountId(Long accountId) {
        return SaftokenPermissionSupport.clean(permissions.listRoleCodesByAccountId(accountId), code -> true);
    }

    @Override
    public List<String> listPermissionCodesByAccountId(Long accountId) {
        return SaftokenPermissionSupport.clean(permissions.listPermissionCodesByAccountId(accountId), PermissionCode::isValid);
    }

    @Override
    public boolean isEnabledUser(Long userId) {
        if (userId == null) {
            return false;
        }
        SysUserDO user = users.selectById(userId);
        return user != null && user.getStatus() == CommonStatusEnum.ENABLED;
    }

    @Override
    public List<String> listRoleCodesByLoginId(Long loginId) {
        if (loginId == null) {
            return List.of();
        }
        if (users.selectById(loginId) != null) {
            return listRoleCodesByUserId(loginId);
        }
        return listRoleCodesByAccountId(loginId);
    }

    @Override
    public List<String> listPermissionCodesByLoginId(Long loginId) {
        if (loginId == null) {
            return List.of();
        }
        if (users.selectById(loginId) != null) {
            return listPermissionCodesByUserId(loginId);
        }
        return listPermissionCodesByAccountId(loginId);
    }

    @Override
    public boolean isEnabledLogin(Long loginId) {
        if (loginId == null) {
            return false;
        }
        SysUserDO byId = users.selectById(loginId);
        if (byId != null) {
            return byId.getStatus() == CommonStatusEnum.ENABLED;
        }
        SysUserDO byAccount = users.findByAccountId(loginId);
        return byAccount != null && byAccount.getStatus() == CommonStatusEnum.ENABLED;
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

    private long countByCode(String code, Long excludeId) {
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysPermissionDO> query =
                Wrappers.<SysPermissionDO>lambdaQuery().eq(SysPermissionDO::getCode, code);
        if (excludeId != null) {
            query.ne(SysPermissionDO::getId, excludeId);
        }
        return permissions.selectCount(query);
    }

    private SysPermissionDO require(SysPermissionDO permission) {
        if (permission == null) {
            throw exception(HTTP_404);
        }
        return permission;
    }

    private SysUserDO requireUser(Long userId) {
        SysUserDO user = userId == null ? null : users.selectById(userId);
        if (user == null) {
            throw exception(HTTP_404);
        }
        return user;
    }

    private SysRoleDO requireRole(Long roleId) {
        SysRoleDO role = roleId == null ? null : roles.selectById(roleId);
        if (role == null) {
            throw exception(HTTP_404);
        }
        return role;
    }

    private PermissionRespVO toResp(SysPermissionDO permission) {
        return new PermissionRespVO(permission.getId(), permission.getCode(), permission.getName(),
                permission.getStatus(), permission.getRemark(), permission.getCreateTime(), permission.getUpdateTime());
    }

    private String validCode(String code) {
        String trimmed = requireTrim(code);
        if (!PermissionCode.isValid(trimmed)) {
            throw exception(HTTP_400);
        }
        return trimmed;
    }

    private String requireTrim(String value) {
        if (value == null) {
            throw exception(HTTP_400);
        }
        String trimmed = value.strip();
        if (trimmed.isEmpty()) {
            throw exception(HTTP_400);
        }
        return trimmed;
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private List<Long> distinct(List<Long> ids) {
        if (ids == null) {
            throw exception(HTTP_400);
        }
        LinkedHashSet<Long> result = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id == null || id <= 0) {
                throw exception(HTTP_400);
            }
            result.add(id);
        }
        return new ArrayList<>(result);
    }
}
