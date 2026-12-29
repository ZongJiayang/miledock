package com.miledock.module.system.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.mybatis.dataobject.BaseDO;
import lombok.Getter;
import lombok.Setter;

/** 系统用户资料，统一账号由 auth_account 维护并通过 accountId 关联。 */
@Getter
@Setter
@TableName("sys_user")
public class SysUserDO extends BaseDO {
    /** 主键。 */
    private Long id;
    /** 统一账号ID，关联 auth_account.id。 */
    private Long accountId;
    /** 用户编码，未删除范围内唯一。 */
    private String code;
    /** 用户名称。 */
    private String name;
    /** 头像地址。 */
    private String avatar;
    /** 状态：ENABLED 启用、DISABLED 停用。 */
    private CommonStatusEnum status;
    /** 备注。 */
    private String remark;
}
