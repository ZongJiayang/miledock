package com.miledock.module.system.service.user;

import com.miledock.framework.common.page.PageResult;
import com.miledock.module.system.controller.admin.user.vo.*;

/** 系统用户资料管理。统一账号由 auth 模块维护，此处只维护 sys_user 及其角色绑定。 */
public interface UserService {
    /** 新增用户资料，统一账号必须已经存在。 */
    Long create(UserCreateReqVO request);
    /** 编辑名称、头像与备注，编码和统一账号固定不可改。 */
    void update(UserUpdateReqVO request);
    /** 逻辑删除并清理角色绑定，最后一名超级管理员禁止删除。 */
    void delete(UserDeleteReqVO request);
    /** 变更启停状态，最后一名超级管理员禁止停用。 */
    void updateStatus(UserStatusReqVO request);
    /** 查询详情。 */
    UserRespVO get(Long id);
    /** 分页查询。 */
    PageResult<UserRespVO> page(UserPageReqVO request);
}
