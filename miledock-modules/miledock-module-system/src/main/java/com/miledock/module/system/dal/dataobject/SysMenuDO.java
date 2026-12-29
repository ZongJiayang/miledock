package com.miledock.module.system.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.mybatis.dataobject.BaseDO;
import lombok.Getter;
import lombok.Setter;

/** 工作台菜单配置。placement 区分顶部导航、账号菜单与应用中心侧栏。 */
@Getter
@Setter
@TableName("sys_menu")
public class SysMenuDO extends BaseDO {
    /** 主键。 */
    private Long id;
    /** 父菜单ID，根节点为 0。 */
    private Long parentId;
    /** 菜单编码，前端稳定标识，未删除范围内唯一。 */
    private String code;
    /** 菜单名称。 */
    private String name;
    /** 前端路由地址，可含查询串如 /appcenter?section=discover；目录可为空。 */
    private String path;
    /** 前端图标名，对应 mileweb 的 Icon 组件。 */
    private String icon;
    /** 所需权限编码，为空表示登录可见；填写时须为权限字面格式。 */
    private String permissionCode;
    /** 展示位置：TOP 顶部导航、ACCOUNT 账号菜单、APPCENTER 应用中心侧栏。 */
    private String placement;
    /** 分组名称，应用中心侧栏分组标题用，顶部与账号菜单可为空。 */
    private String groupName;
    /** 是否需要账密账号登录，游客身份不可见。 */
    private Boolean requiresAccount;
    /** 是否在用户端展示，隐藏项仅在完整管理树中出现。 */
    private Boolean visible;
    /** 同级排序，数值小者在前。 */
    private Integer sort;
    /** 状态：ENABLED 启用、DISABLED 停用。 */
    private CommonStatusEnum status;
    /** 备注。 */
    private String remark;
}
