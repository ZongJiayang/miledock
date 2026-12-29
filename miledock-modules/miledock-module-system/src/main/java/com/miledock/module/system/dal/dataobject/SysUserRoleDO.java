package com.miledock.module.system.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.mybatis.dataobject.BaseDO;
import lombok.Getter;
import lombok.Setter;

/** 用户与角色的关联关系，一个用户可分配多个角色。 */
@Getter
@Setter
@TableName("sys_user_role")
public class SysUserRoleDO extends BaseDO {
    /** 主键。 */
    private Long id;
    /** 系统用户ID，关联 sys_user.id。 */
    private Long userId;
    /** 角色ID，关联 sys_role.id。 */
    private Long roleId;
}
