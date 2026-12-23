package com.miledock.module.user.dal.dataobject;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.mybatis.dataobject.BaseDO;

import lombok.Getter;
import lombok.Setter;

/** 账号表实体。 */
@TableName("sys_account")
@Getter
@Setter
public class AccountDO extends BaseDO {
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属用户 */
    private Long userId;

    /** 账号类型 */
    private String accountType;

    /** 账号标识 */
    private String identifier;

    /** 加盐密码哈希 */
    private String credential;

    /** 状态 */
    private CommonStatusEnum status;

    /** 已验证 */
    private Boolean verified;
}
