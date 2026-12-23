package com.miledock.framework.mybatis.dataobject;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** 业务表审计字段。 */
@Getter
@Setter
public abstract class BaseDO {
    /** 创建人 */
    @TableField(fill = FieldFill.INSERT)
    private Long creator;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createTime;

    /** 修改人 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updater;

    /** 修改时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updateTime;

    /** 逻辑删除 */
    @TableLogic(value = "false", delval = "true")
    private Boolean deleted;
}
