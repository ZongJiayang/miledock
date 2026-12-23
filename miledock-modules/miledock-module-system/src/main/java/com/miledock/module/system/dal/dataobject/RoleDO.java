package com.miledock.module.system.dal.dataobject;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.mybatis.dataobject.BaseDO;

import lombok.Getter;
import lombok.Setter;

/** 角色表实体。 */
@TableName("sys_role")
@Getter
@Setter
public class RoleDO extends BaseDO {
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 角色名 */
    private String name;

    /** 角色编码 */
    private String code;

    /** 排序 */
    private Integer sort;

    /** 状态 */
    private CommonStatusEnum status;

    /** 内置或自定义 */
    private String type;

    /** 备注 */
    private String remark;
}
