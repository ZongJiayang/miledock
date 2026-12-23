package com.miledock.module.system.service.permission;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.*;
import static com.miledock.framework.common.util.ServiceExceptionUtil.*;
import static com.miledock.module.system.enums.ErrorCodeConstants.*;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.satoken.config.PermissionCode;
import com.miledock.framework.satoken.context.LoginContext;
import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.api.permission.dto.PermissionDTO;
import com.miledock.module.system.controller.admin.permission.vo.RoleMenuReqVO;
import com.miledock.module.system.controller.admin.permission.vo.UserRoleReqVO;
import com.miledock.module.system.dal.dataobject.MenuDO;
import com.miledock.module.system.dal.dataobject.RoleDO;
import com.miledock.module.system.dal.dataobject.RoleMenuDO;
import com.miledock.module.system.dal.dataobject.UserRoleDO;
import com.miledock.module.system.dal.mapper.MenuMapper;
import com.miledock.module.system.dal.mapper.RoleMapper;
import com.miledock.module.system.dal.mapper.RoleMenuMapper;
import com.miledock.module.system.dal.mapper.UserRoleMapper;
import com.miledock.module.system.enums.RoleType;
import com.miledock.module.system.service.menu.MenuService;
import com.miledock.module.user.api.role.RoleCodes;
import com.miledock.module.user.api.user.UserApi;
import com.miledock.module.user.api.user.UserChanging;
import com.miledock.module.user.api.user.dto.UserCreateReqDTO;

import lombok.RequiredArgsConstructor;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** 授权管理实现。 */
@Service
@RequiredArgsConstructor
public class PermissionServiceImpl implements PermissionService {
    private static final Pattern ROLE_CODE = Pattern.compile("[a-z][a-z0-9_]*");

    private final RoleMapper roles;
    private final MenuMapper menus;
    private final UserRoleMapper userRoles;
    private final RoleMenuMapper roleMenus;
    private final UserApi users;
    private final MenuService menuService;
    private final LoginContext context;

    @Override
    public List<Long> roleIds(long userId) {
        users.getUser(userId);
        return userRoles
                .selectList(Wrappers.<UserRoleDO>lambdaQuery().eq(UserRoleDO::getUserId, userId))
                .stream()
                .map(UserRoleDO::getRoleId)
                .toList();
    }

    @Override
    public List<Long> menuIds(long roleId) {
        require(roles.selectById(roleId) != null, HTTP_404);
        return roleMenus
                .selectList(Wrappers.<RoleMenuDO>lambdaQuery().eq(RoleMenuDO::getRoleId, roleId))
                .stream()
                .map(RoleMenuDO::getMenuId)
                .toList();
    }

    @Override
    public PermissionDTO info(long uid) {
        if (users.getUser(uid).status() != CommonStatusEnum.ENABLED)
            return new PermissionDTO(List.of(), List.of());
        return new PermissionDTO(roleCodes(uid), permissionCodes(uid));
    }

    @Override
    public List<String> effectiveRoles(long uid) {
        return users.countEnabled(List.of(uid)) == 0 ? List.of() : roleCodes(uid);
    }

    @Override
    public List<String> effectivePermissions(long uid) {
        return users.countEnabled(List.of(uid)) == 0 ? List.of() : permissionCodes(uid);
    }

    private List<String> roleCodes(long uid) {
        return roles.forUser(uid).stream()
                .filter(
                        role ->
                                !RoleCodes.SUPER_ADMIN.equals(role.getCode())
                                        || RoleType.BUILTIN.name().equals(role.getType()))
                .map(RoleDO::getCode)
                .filter(code -> ROLE_CODE.matcher(code).matches())
                .toList();
    }

    private List<String> permissionCodes(long uid) {
        return menus.granted(uid).stream()
                .map(MenuDO::getPermission)
                .filter(PermissionCode::isValid)
                .distinct()
                .toList();
    }

    @Override
    public List<MenuNodeDTO> tree(long uid) {
        return users.getUser(uid).status() == CommonStatusEnum.ENABLED
                ? menuService.forUser(uid)
                : List.of();
    }

    private Long lock() {
        Long id = roles.lock();
        require(id != null, PROTECTED);
        return id;
    }

    private List<Long> admins(long role) {
        return userRoles
                .selectList(Wrappers.<UserRoleDO>lambdaQuery().eq(UserRoleDO::getRoleId, role))
                .stream()
                .map(UserRoleDO::getUserId)
                .toList();
    }

    /** 仅首次创建，拒绝将已经注册的同名账号自动提升为管理员。 */
    @Transactional
    @Override
    public void bootstrap(UserCreateReqDTO account) {
        long role = lock();
        if (users.countEnabled(admins(role)) == 0) bind(users.register(account), Set.of(role));
    }

    @Transactional
    @Override
    public void bindDefault(long uid) {
        var role =
                roles.selectOne(
                        Wrappers.<RoleDO>lambdaQuery()
                                .eq(RoleDO::getCode, RoleCodes.USER)
                                .eq(RoleDO::getType, RoleType.BUILTIN.name())
                                .eq(RoleDO::getStatus, CommonStatusEnum.ENABLED));
        require(role != null, INVALID_GRANT);
        bind(uid, Set.of(role.getId()));
    }

    private void bind(long uid, Set<Long> ids) {
        if (!ids.isEmpty()) userRoles.insertAll(uid, ids, context.id());
    }

    private void remove(long uid) {
        userRoles.delete(Wrappers.<UserRoleDO>lambdaQuery().eq(UserRoleDO::getUserId, uid));
    }

    private void protect(long uid, long role) {
        var ids = admins(role);
        if (ids.contains(uid))
            require(
                    users.countEnabled(ids.stream().filter(id -> id != uid).toList()) > 0,
                    PROTECTED);
    }

    /** 与用户停用和删除处在同一事务内。 */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    @Override
    public void changing(UserChanging event) {
        protect(event.userId(), lock());
        if (event.delete()) remove(event.userId());
    }

    @Transactional
    @Override
    public void assignUser(UserRoleReqVO req) {
        long role = lock();
        long uid = req.userId();
        users.getUser(uid);
        var ids = new HashSet<>(req.roleIds());
        if (!ids.contains(role)) protect(uid, role);
        require(ids.isEmpty() || roles.selectByIds(ids).size() == ids.size(), INVALID_GRANT);
        remove(uid);
        bind(uid, ids);
    }

    @Transactional
    @Override
    public void assignRole(RoleMenuReqVO req) {
        require(req.roleId() != lock(), PROTECTED);
        require(roles.selectById(req.roleId()) != null, INVALID_GRANT);
        var ids = new HashSet<>(req.menuIds());
        require(ids.isEmpty() || menus.selectByIds(ids).size() == ids.size(), INVALID_GRANT);
        roleMenus.delete(
                Wrappers.<RoleMenuDO>lambdaQuery().eq(RoleMenuDO::getRoleId, req.roleId()));
        if (!ids.isEmpty()) roleMenus.insertAll(req.roleId(), ids, context.id());
    }
}
