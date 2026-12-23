package com.miledock.module.system.convert.role;

import com.miledock.module.system.controller.admin.role.vo.RoleRespVO;
import com.miledock.module.system.controller.admin.role.vo.RoleSaveReqVO;
import com.miledock.module.system.dal.dataobject.RoleDO;

import org.mapstruct.*;

/** 角色对象转换。 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface RoleConvert {
    RoleRespVO view(RoleDO obj);

    RoleDO entity(RoleSaveReqVO req);
}
