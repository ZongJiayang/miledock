package com.miledock.module.system.service.role;

import com.miledock.framework.common.page.PageResult;
import com.miledock.module.system.controller.admin.role.vo.*;

import java.util.List;

/** RBAC 角色管理。 */
public interface RoleService {
    /** 新增角色，默认启用。 */
    Long create(RoleCreateReqVO request);
    /** 编辑角色，内置角色编码禁止变更。 */
    void update(RoleUpdateReqVO request);
    /** 逻辑删除，内置角色禁止删除，并清理全部绑定。 */
    void delete(RoleDeleteReqVO request);
    /** 变更状态，内置角色禁止停用。 */
    void updateStatus(RoleStatusReqVO request);
    /** 查询详情。 */
    RoleRespVO get(Long id);
    /** 分页查询。 */
    PageResult<RoleRespVO> page(RolePageReqVO request);
    /** 查询全部启用角色，供分配下拉使用。 */
    List<RoleRespVO> simpleList();
}
