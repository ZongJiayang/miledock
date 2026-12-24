package com.miledock.module.auth.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.mybatis.dataobject.BaseDO;
import lombok.Getter;
import lombok.Setter;

/** 应用登记记录及用于废止已签发会话的版本。 */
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
    /** 应用启停状态。 */
    private CommonStatusEnum status;
    /** 应用会话版本，停用时递增。 */
    private Long sessionVersion;
}
