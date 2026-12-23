package com.miledock.module.system.service.role;

import com.miledock.framework.common.page.PageResult;
import com.miledock.module.system.controller.admin.role.vo.RolePageReqVO;
import com.miledock.module.system.controller.admin.role.vo.RoleRespVO;
import com.miledock.module.system.controller.admin.role.vo.RoleSaveReqVO;
import com.miledock.module.system.controller.admin.role.vo.RoleStatusReqVO;

import java.util.List;

/** 角色管理。 */
public interface RoleService {
    Long create(RoleSaveReqVO req);

    void update(RoleSaveReqVO req);

    void delete(long id);

    void status(RoleStatusReqVO req);

    RoleRespVO get(long id);

    PageResult<RoleRespVO> page(RolePageReqVO req);

    List<RoleRespVO> simpleList();
}
