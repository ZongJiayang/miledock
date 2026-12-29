package com.miledock.module.auth.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.mybatis.dataobject.BaseDO;
import lombok.Getter;
import lombok.Setter;

/** 认证接入应用登记及业务身份范围。 */
@Getter
@Setter
@TableName("auth_app")
public class AppDO extends BaseDO {
    /** 应用主键。 */
    private Long id;
    /** 创建后固定的应用编码。 */
    private String appKey;
    /** 应用名称。 */
    private String name;
    /** 应用说明。 */
    private String description;
    /** 业务身份来源系统编码。 */
    private String subjectSource;
    /** 业务身份命名空间。 */
    private String subjectScope;
    /** 接入的业务身份类型。 */
    private String subjectType;
    /** 业务身份生命周期管理方：AUTH 或 BUSINESS。 */
    private String lifecycleManager;
    /** 应用启停状态。 */
    private CommonStatusEnum status;
    /** 应用会话版本，停用或删除应用时由数据库触发器递增，旧版本会话签发后失效。 */
    private Long sessionVersion;
}
