package com.miledock.module.system.dal.dataobject;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.mybatis.dataobject.BaseDO;

import lombok.Getter;
import lombok.Setter;

/** 菜单权限表实体。 */
@TableName("sys_menu")
@Getter
@Setter
public class MenuDO extends BaseDO {
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 父节点（零为根） */
    private Long parentId;

    /** 名称 */
    private String name;

    /** 目录菜单或按钮 */
    private String type;

    /** 权限标识 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String permission;

    /** 路由 */
    private String path;

    /** 组件 */
    private String component;

    /** 组件名 */
    private String componentName;

    /** 图标 */
    private String icon;

    /** 排序 */
    private Integer sort;

    /** 可见 */
    private Boolean visible;

    /** 缓存页面 */
    private Boolean keepAlive;

    /** 状态 */
    private CommonStatusEnum status;

    /** 备注 */
    private String remark;
}
