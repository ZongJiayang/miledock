package com.miledock.module.system.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.mybatis.dataobject.BaseDO;
import lombok.Getter;
import lombok.Setter;

/** 角色与菜单的关联关系，决定用户端可见菜单。 */
@Getter
@Setter
@TableName("sys_role_menu")
public class SysRoleMenuDO extends BaseDO {
    /** 主键。 */
    private Long id;
    /** 角色ID，关联 sys_role.id。 */
    private Long roleId;
    /** 菜单ID，关联 sys_menu.id。 */
    private Long menuId;
}
