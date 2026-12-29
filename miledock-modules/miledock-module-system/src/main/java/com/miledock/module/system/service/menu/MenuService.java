package com.miledock.module.system.service.menu;

import com.miledock.module.system.controller.admin.menu.vo.*;

import java.util.List;

/** 工作台菜单配置维护与用户端树形解析。 */
public interface MenuService {
    /** 新增菜单，默认启用且可见。 */
    Long create(MenuCreateReqVO request);

    /** 编辑菜单，禁止形成环路或挂到停用父级之外。 */
    void update(MenuUpdateReqVO request);

    /** 逻辑删除并清理角色绑定，存在子菜单时拒绝。 */
    void delete(MenuDeleteReqVO request);

    /** 变更启停状态，停用父级使子树在用户端失效。 */
    void updateStatus(MenuStatusReqVO request);

    /** 查询详情。 */
    MenuRespVO get(Long id);

    /** 查询完整菜单树，含禁用与隐藏项，供管理端配置使用。 */
    List<MenuRespVO> tree();

    /** 查询角色现行菜单主键集合。 */
    List<Long> listRoleMenuIds(Long roleId);

    /** 整体替换角色菜单并去重，空集合表示清空。 */
    void assignRoleMenu(RoleMenuAssignReqVO request);

    /** 按系统用户查询有效菜单树，仅启用且可见并经角色授予。 */
    List<MenuRespVO> treeByUserId(Long userId);

    /** 按统一账号查询有效菜单树。 */
    List<MenuRespVO> treeByAccountId(Long accountId);

    /** 按登录ID查询有效菜单树，优先按用户主键、查不到时按统一账号回退。 */
    List<MenuRespVO> treeByLoginId(Long loginId);
}
