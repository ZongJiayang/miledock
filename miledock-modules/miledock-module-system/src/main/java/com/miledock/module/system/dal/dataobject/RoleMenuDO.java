package com.miledock.module.system.dal.dataobject;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** 角色菜单表实体。 */
@TableName("sys_role_menu")
@Getter
@Setter
public class RoleMenuDO {
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 角色 */
    private Long roleId;

    /** 菜单 */
    private Long menuId;

    /** 创建人 */
    private Long creator;

    /** 创建时间 */
    private OffsetDateTime createTime;
}
