package com.miledock.module.appbackend.service.data.model;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;

import java.util.List;

/** 分页查询结果，list 为按 select 顺序裁剪后的记录数组，记录 ID 为字符串。 */
public record PageResult(ArrayNode list, long total, int page, int pageSize) {}
