package com.miledock.module.appbackend.dal.dataobject;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** 声明式数据接口定义与当前草稿。 */
@Getter
@Setter
public class AppDataEndpointDO {
    /** 主键。 */
    private Long id;
    /** 所属应用主键。 */
    private Long appId;
    /** 绑定虚拟表主键。 */
    private Long tableId;
    /** 应用内接口标识。 */
    private String endpointCode;
    /** 接口名称。 */
    private String name;
    /** 操作类型。 */
    private String op;
    /** 当前草稿配置 JSON 文本。 */
    private String draftConfig;
    /** 当前发布版本号。 */
    private Integer publishedVersion;
    /** 状态：DRAFT / PUBLISHED / DISABLED。 */
    private String status;
    /** 创建时间。 */
    private OffsetDateTime createTime;
    /** 更新时间。 */
    private OffsetDateTime updateTime;
}
