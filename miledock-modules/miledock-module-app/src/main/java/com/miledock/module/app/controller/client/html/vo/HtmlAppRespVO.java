package com.miledock.module.app.controller.client.html.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/** 单文件应用摘要，按编码打开时附带 HTML 正文。 */
public record HtmlAppRespVO(
        @Schema(description = "作品唯一编码") String appCode,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Schema(description = "关联的应用中心编码，独立作品不返回") String centerCode,
        @Schema(description = "应用名称") String name,
        @Schema(description = "上传文件名") String fileName,
        @Schema(description = "文件大小，单位字节") int size,
        @Schema(description = "创建时间") OffsetDateTime createTime,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Schema(description = "关联应用的图标 JSON 文本，未设置时省略") String appearanceJson,
        @Schema(description = "资源版本，重新上传后更新") String version,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Schema(description = "仅详情返回的 HTML 源文") String source,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Schema(description = "仅多文件应用详情返回，资源路径到 Base64 内容的 JSON 对象文本") String assets) {}
