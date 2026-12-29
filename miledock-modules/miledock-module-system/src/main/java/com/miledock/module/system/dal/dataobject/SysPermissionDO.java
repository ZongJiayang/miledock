package com.miledock.module.system.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.mybatis.dataobject.BaseDO;
import lombok.Getter;
import lombok.Setter;

/** RBAC 操作权限定义，编码格式为 模块:资源:操作。 */
@Getter
@Setter
@TableName("sys_permission")
public class SysPermissionDO extends BaseDO {
    /** 主键。 */
    private Long id;
    /** 权限编码，例如 system:user:query，未删除范围内唯一。 */
    private String code;
    /** 权限名称。 */
    private String name;
    /** 状态：ENABLED 启用、DISABLED 停用。 */
    private CommonStatusEnum status;
    /** 备注。 */
    private String remark;
}
