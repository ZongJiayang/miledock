package com.miledock.module.system.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.mybatis.dataobject.BaseDO;
import lombok.Getter;
import lombok.Setter;

/** RBAC 角色定义，授权统一通过角色授予。 */
@Getter
@Setter
@TableName("sys_role")
public class SysRoleDO extends BaseDO {
    /** 主键。 */
    private Long id;
    /** 角色编码，未删除范围内唯一。 */
    private String code;
    /** 角色名称。 */
    private String name;
    /** 状态：ENABLED 启用、DISABLED 停用。 */
    private CommonStatusEnum status;
    /** 备注。 */
    private String remark;
}
