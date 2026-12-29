package com.miledock.module.system.service.permission;

import com.miledock.framework.common.page.PageResult;
import com.miledock.module.system.controller.admin.permission.vo.*;

import java.util.List;

/** RBAC 权限定义与授权分配。 */
public interface PermissionService {
    /** 新增权限，默认启用并校验字面格式。 */
    Long create(PermissionCreateReqVO request);
    /** 编辑权限。 */
    void update(PermissionUpdateReqVO request);
    /** 逻辑删除并清理角色绑定。 */
    void delete(PermissionDeleteReqVO request);
    /** 变更启停状态。 */
    void updateStatus(PermissionStatusReqVO request);
    /** 查询详情。 */
    PermissionRespVO get(Long id);
    /** 分页查询。 */
    PageResult<PermissionRespVO> page(PermissionPageReqVO request);
    /** 查询用户现行角色主键集合。 */
    List<Long> listUserRoleIds(Long userId);
    /** 整体替换用户角色并去重，空集合表示清空。 */
    void assignUserRole(UserRoleAssignReqVO request);
    /** 查询角色现行权限主键集合。 */
    List<Long> listRolePermissionIds(Long roleId);
    /** 整体替换角色权限并去重，内置超级管理员角色禁止改写。 */
    void assignRolePermission(RolePermissionAssignReqVO request);
    /** 查询用户有效角色与权限编码。 */
    UserPermissionRespVO getUserPermissions(Long userId);
    /** 按系统用户解析有效角色与权限编码。 */
    List<String> listRoleCodesByUserId(Long userId);
    /** 按系统用户解析有效权限编码。 */
    List<String> listPermissionCodesByUserId(Long userId);
    /** 按统一账号解析有效角色编码。 */
    List<String> listRoleCodesByAccountId(Long accountId);
    /** 按统一账号解析有效权限编码。 */
    List<String> listPermissionCodesByAccountId(Long accountId);
    /** 判断用户是否仍为启用状态。 */
    boolean isEnabledUser(Long userId);
    /** 按登录ID解析：先按 sys_user 主键，查不到时按统一账号回退（兼容现会话主体不一致场景）。 */
    List<String> listRoleCodesByLoginId(Long loginId);
    /** 按登录ID解析有效权限编码，规则同角色解析。 */
    List<String> listPermissionCodesByLoginId(Long loginId);
    /** 判断登录ID对应用户是否启用，规则同上。 */
    boolean isEnabledLogin(Long loginId);
}
