package com.miledock.module.auth.dal.dataobject;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** 登录日志表实体。 */
@TableName("sys_login_log")
@Getter
@Setter
public class LoginLogDO {
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户 */
    private Long userId;

    /** 脱敏账号 */
    private String identifier;

    /** 登录方式 */
    private String loginType;

    /** 来源地址 */
    private String ip;

    /** 客户端 */
    private String userAgent;

    /** 成功 */
    private Boolean success;

    /** 失败原因 */
    private String reason;

    /** 链路号 */
    private String traceId;

    /** 登录时间 */
    private OffsetDateTime loginTime;
}
