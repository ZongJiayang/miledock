package com.miledock.module.appbackend.controller.client.data.vo;

import java.util.List;

/** 导入完成后可在后端服务中查看的资源。 */
public record AppDataBundleImportRespVO(
        // 本次导入或复用的数据表编码，按配置顺序返回。
        List<String> tableCodes,
        // 本次导入或复用的接口编码，按配置顺序返回。
        List<String> endpointCodes) {}
