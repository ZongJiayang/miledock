package com.miledock.module.app.controller.admin.defaulttag.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/** 默认标签列表与编辑返回的标签信息。 */
public record DefaultTagRespVO(
        @Schema(description = "默认标签主键") Long id,
        @Schema(description = "标签名称") String name,
        @Schema(description = "跳转网址") String url,
        @Schema(description = "网站图标地址或图片 Data URL，未设置时为空") String icon,
        @Schema(description = "图标底色，未设置时为空") String color,
        @Schema(description = "分组名称，首次进入桌面时作为同名文件夹，未设置时为空") String groupName,
        @Schema(description = "状态：ENABLED 启用、DISABLED 停用，停用后不会下发到桌面") CommonStatusEnum status,
        @Schema(description = "是否展示：为 true 时在未登录或首次登录进入我的空间时展示") Boolean visible,
        @Schema(description = "排序值，越小越靠前") Integer sort,
        @Schema(description = "创建时间") OffsetDateTime createTime,
        @Schema(description = "更新时间") OffsetDateTime updateTime) {}
