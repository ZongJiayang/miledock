package com.miledock.module.system.dal.dataobject;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** 用户角色表实体。 */
@TableName("sys_user_role")
@Getter
@Setter
public class UserRoleDO {
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户 */
    private Long userId;

    /** 角色 */
    private Long roleId;

    /** 创建人 */
    private Long creator;

    /** 创建时间 */
    private OffsetDateTime createTime;
}
