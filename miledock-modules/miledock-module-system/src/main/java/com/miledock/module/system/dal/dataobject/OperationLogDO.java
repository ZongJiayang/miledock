package com.miledock.module.system.dal.dataobject;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** 操作日志表实体。 */
@TableName("sys_operation_log")
@Getter
@Setter
public class OperationLogDO {
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人 */
    private Long userId;

    /** 模块 */
    private String module;

    /** 操作类型 */
    private String action;

    /** 操作内容 */
    private String content;

    /** 请求方法 */
    private String method;

    /** 请求路径 */
    private String path;

    /** 脱敏请求摘要 */
    private String requestInfo;

    /** 来源地址 */
    private String ip;

    /** 成功 */
    private Boolean success;

    /** 耗时毫秒 */
    private Long duration;

    /** 链路号 */
    private String traceId;

    /** 操作时间 */
    private OffsetDateTime operateTime;
}
