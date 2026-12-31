package com.miledock.module.appbackend.service.data;

import com.miledock.module.appbackend.controller.client.data.vo.AppDataInvokeReqVO;
import tools.jackson.databind.JsonNode;

/** HTML 应用调用已发布接口的服务，固定使用 PROD 环境并执行完整安全校验链。 */
public interface AppDataInvokeService {
    /** 执行已发布且启用的接口，返回结构化结果。 */
    JsonNode invoke(AppDataInvokeReqVO request);
}
