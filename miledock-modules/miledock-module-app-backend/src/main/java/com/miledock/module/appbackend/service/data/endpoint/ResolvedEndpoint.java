package com.miledock.module.appbackend.service.data.endpoint;

import com.miledock.module.appbackend.enums.EndpointOp;
import com.miledock.module.appbackend.service.data.model.TableSchema;
import tools.jackson.databind.JsonNode;

/** 已解析并校验通过的接口执行目标，表编码、Schema 与执行计划均来自服务端。 */
public record ResolvedEndpoint(String tableCode, TableSchema schema, EndpointOp op, EndpointPlan plan,
                               JsonNode config) {}
