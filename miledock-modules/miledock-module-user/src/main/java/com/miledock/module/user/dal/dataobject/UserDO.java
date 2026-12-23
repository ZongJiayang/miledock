package com.miledock.module.user.dal.dataobject;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.mybatis.dataobject.BaseDO;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** 用户表实体。 */
@TableName("sys_user")
@Getter
@Setter
public class UserDO extends BaseDO {
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 稳定业务标识 */
    private String code;

    /** 昵称 */
    private String nickname;

    /** 头像 */
    private String avatar;

    /** 状态 */
    private CommonStatusEnum status;

    /** 备注 */
    private String remark;

    /** 最近登录地址 */
    private String lastLoginIp;

    /** 最近登录时间 */
    private OffsetDateTime lastLoginTime;
}
