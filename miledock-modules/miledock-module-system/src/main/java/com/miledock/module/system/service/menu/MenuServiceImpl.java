package com.miledock.module.system.service.menu;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_400;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_409;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.common.model.CurrentUser;
import com.miledock.framework.satoken.config.PermissionCode;
import com.miledock.module.system.controller.admin.menu.vo.MenuCreateReqVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuDeleteReqVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuRespVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuStatusReqVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuUpdateReqVO;
import com.miledock.module.system.controller.admin.menu.vo.RoleMenuAssignReqVO;
import com.miledock.module.system.dal.dataobject.SysMenuDO;
import com.miledock.module.system.dal.dataobject.SysRoleDO;
import com.miledock.module.system.dal.dataobject.SysRoleMenuDO;
import com.miledock.module.system.dal.mapper.SysMenuMapper;
import com.miledock.module.system.dal.mapper.SysRoleMapper;
import com.miledock.module.system.dal.mapper.SysRoleMenuMapper;
import com.miledock.module.system.dal.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 菜单配置维护。树形组装规则：父级停用或隐藏时子树不在用户端出现，孤儿节点提升为根。 */
@Service
@RequiredArgsConstructor
public class MenuServiceImpl implements MenuService {
    private static final Set<String> PLACEMENTS = Set.of("TOP", "ACCOUNT", "APPCENTER");

    private final SysMenuMapper menus;
    private final SysRoleMapper roles;
    private final SysUserMapper users;
    private final SysRoleMenuMapper roleMenus;
    private final CurrentUser currentUser;

    @Override
    @Transactional
    public Long create(MenuCreateReqVO request) {
        String code = requireTrim(request.getCode());
        String name = requireTrim(request.getName());
        String placement = validPlacement(request.getPlacement());
        validPermissionCode(request.getPermissionCode());
        long parentId = request.getParentId() == null ? 0L : request.getParentId();
        validParent(parentId, null);
        if (countByCode(code, null) > 0) {
            throw exception(HTTP_409);
        }
        SysMenuDO menu = new SysMenuDO();
        menu.setParentId(parentId);
        menu.setCode(code);
        menu.setName(name);
        menu.setPath(blankToNull(request.getPath()));
        menu.setIcon(blankToNull(request.getIcon()));
        menu.setPermissionCode(blankToNull(request.getPermissionCode()));
        menu.setPlacement(placement);
        menu.setGroupName(blankToNull(request.getGroupName()));
        menu.setRequiresAccount(Boolean.TRUE.equals(request.getRequiresAccount()));
        menu.setVisible(request.getVisible() == null || Boolean.TRUE.equals(request.getVisible()));
        menu.setSort(request.getSort() == null ? 0 : request.getSort());
        menu.setRemark(blankToNull(request.getRemark()));
        menu.setStatus(CommonStatusEnum.ENABLED);
        menus.insert(menu);
        return menu.getId();
    }

    @Override
    @Transactional
    public void update(MenuUpdateReqVO request) {
        SysMenuDO menu = require(menus.lockById(request.getId()));
        String code = requireTrim(request.getCode());
        String name = requireTrim(request.getName());
        String placement = validPlacement(request.getPlacement());
        validPermissionCode(request.getPermissionCode());
        long parentId = request.getParentId();
        if (parentId == menu.getId()) {
            throw exception(HTTP_400);
        }
        validParent(parentId, menu.getId());
        if (isDescendant(parentId, menu.getId())) {
            throw exception(HTTP_400);
        }
        if (!code.equals(menu.getCode()) && countByCode(code, menu.getId()) > 0) {
            throw exception(HTTP_409);
        }
        menu.setParentId(parentId);
        menu.setCode(code);
        menu.setName(name);
        menu.setPath(blankToNull(request.getPath()));
        menu.setIcon(blankToNull(request.getIcon()));
        menu.setPermissionCode(blankToNull(request.getPermissionCode()));
        menu.setPlacement(placement);
        menu.setGroupName(blankToNull(request.getGroupName()));
        menu.setRequiresAccount(Boolean.TRUE.equals(request.getRequiresAccount()));
        menu.setVisible(Boolean.TRUE.equals(request.getVisible()));
        menu.setSort(request.getSort());
        menu.setRemark(blankToNull(request.getRemark()));
        menus.updateById(menu);
    }

    @Override
    @Transactional
    public void delete(MenuDeleteReqVO request) {
        SysMenuDO menu = require(menus.lockById(request.getId()));
        long children = menus.selectCount(Wrappers.<SysMenuDO>lambdaQuery().eq(SysMenuDO::getParentId, menu.getId()));
        if (children > 0) {
            throw exception(HTTP_400);
        }
        roleMenus.deleteAllByMenuId(menu.getId(), currentUser.id());
        menus.deleteById(menu.getId());
    }

    @Override
    @Transactional
    public void updateStatus(MenuStatusReqVO request) {
        SysMenuDO menu = require(menus.lockById(request.getId()));
        menu.setStatus(request.getStatus());
        menus.updateById(menu);
    }

    @Override
    public MenuRespVO get(Long id) {
        return toResp(require(menus.selectById(id)));
    }

    @Override
    public List<MenuRespVO> tree() {
        List<SysMenuDO> all = menus.selectList(Wrappers.<SysMenuDO>lambdaQuery()
                .orderByAsc(SysMenuDO::getSort).orderByAsc(SysMenuDO::getId));
        return buildTree(all, false);
    }

    @Override
    public List<Long> listRoleMenuIds(Long roleId) {
        requireRole(roleId);
        List<SysRoleMenuDO> links = roleMenus.selectList(Wrappers.<SysRoleMenuDO>lambdaQuery()
                .eq(SysRoleMenuDO::getRoleId, roleId).orderByAsc(SysRoleMenuDO::getId));
        List<Long> result = new ArrayList<>();
        for (SysRoleMenuDO link : links) {
            result.add(link.getMenuId());
        }
        return result;
    }

    @Override
    @Transactional
    public void assignRoleMenu(RoleMenuAssignReqVO request) {
        SysRoleDO lockedRole = roles.lockById(request.getRoleId());
        if (lockedRole == null) {
            throw exception(HTTP_404);
        }
        List<Long> menuIds = distinct(request.getMenuIds());
        for (Long menuId : menuIds) {
            if (menus.selectById(menuId) == null) {
                throw exception(HTTP_400);
            }
        }
        Long actor = currentUser.id();
        roleMenus.deleteAllByRoleId(lockedRole.getId(), actor);
        if (!menuIds.isEmpty()) {
            roleMenus.insertAll(lockedRole.getId(), menuIds, actor);
        }
    }

    @Override
    public List<MenuRespVO> treeByUserId(Long userId) {
        return buildTree(menus.listByUserId(userId), true);
    }

    @Override
    public List<MenuRespVO> treeByAccountId(Long accountId) {
        return buildTree(menus.listByAccountId(accountId), true);
    }

    @Override
    public List<MenuRespVO> treeByLoginId(Long loginId) {
        if (loginId == null) {
            return List.of();
        }
        if (users.selectById(loginId) != null) {
            return treeByUserId(loginId);
        }
        return treeByAccountId(loginId);
    }

    /** 组树：管理树保留全部层级；用户树仅保留可达链，父级缺失时子菜单提升为根。 */
    private List<MenuRespVO> buildTree(List<SysMenuDO> list, boolean userVisibleOnly) {
        Map<Long, MenuRespVO> byId = new LinkedHashMap<>();
        for (SysMenuDO menu : list) {
            byId.put(menu.getId(), toResp(menu));
        }
        List<MenuRespVO> roots = new ArrayList<>();
        for (SysMenuDO menu : list) {
            MenuRespVO node = byId.get(menu.getId());
            Long parentId = menu.getParentId() == null ? 0L : menu.getParentId();
            MenuRespVO parent = parentId == 0L ? null : byId.get(parentId);
            // 管理树保留全部层级；用户树查询已过滤停用/隐藏项，父级不在集合内时子项提升为根。
            if (parent == null) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }
        return roots;
    }

    private boolean isDescendant(long candidateParentId, long menuId) {
        long current = candidateParentId;
        Set<Long> seen = new LinkedHashSet<>();
        while (current != 0L && seen.add(current)) {
            if (current == menuId) {
                return true;
            }
            SysMenuDO parent = menus.selectById(current);
            if (parent == null) {
                return false;
            }
            current = parent.getParentId() == null ? 0L : parent.getParentId();
        }
        return false;
    }

    private void validParent(long parentId, Long selfId) {
        if (parentId == 0L) {
            return;
        }
        if (selfId != null && parentId == selfId) {
            throw exception(HTTP_400);
        }
        if (menus.selectById(parentId) == null) {
            throw exception(HTTP_400);
        }
    }

    private String validPlacement(String placement) {
        String trimmed = requireTrim(placement);
        if (!PLACEMENTS.contains(trimmed)) {
            throw exception(HTTP_400);
        }
        return trimmed;
    }

    private void validPermissionCode(String code) {
        String trimmed = blankToNull(code);
        if (trimmed != null && !PermissionCode.isValid(trimmed)) {
            throw exception(HTTP_400);
        }
    }

    private long countByCode(String code, Long excludeId) {
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysMenuDO> query =
                Wrappers.<SysMenuDO>lambdaQuery().eq(SysMenuDO::getCode, code);
        if (excludeId != null) {
            query.ne(SysMenuDO::getId, excludeId);
        }
        return menus.selectCount(query);
    }

    private SysMenuDO require(SysMenuDO menu) {
        if (menu == null) {
            throw exception(HTTP_404);
        }
        return menu;
    }

    private SysRoleDO requireRole(Long roleId) {
        SysRoleDO role = roleId == null ? null : roles.selectById(roleId);
        if (role == null) {
            throw exception(HTTP_404);
        }
        return role;
    }

    private MenuRespVO toResp(SysMenuDO menu) {
        return new MenuRespVO(menu.getId(), menu.getParentId(), menu.getCode(), menu.getName(), menu.getPath(),
                menu.getIcon(), menu.getPermissionCode(), menu.getPlacement(), menu.getGroupName(),
                menu.getRequiresAccount(), menu.getVisible(), menu.getSort(), menu.getStatus(), menu.getRemark(),
                menu.getCreateTime(), menu.getUpdateTime(), new ArrayList<>());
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
