package com.miledock.module.system.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.mybatis.dataobject.BaseDO;
import lombok.Getter;
import lombok.Setter;

/** 角色与权限的关联关系，一个角色可授予多个权限。 */
@Getter
@Setter
@TableName("sys_role_permission")
public class SysRolePermissionDO extends BaseDO {
    /** 主键。 */
    private Long id;
    /** 角色ID，关联 sys_role.id。 */
    private Long roleId;
    /** 权限ID，关联 sys_permission.id。 */
    private Long permissionId;
}
