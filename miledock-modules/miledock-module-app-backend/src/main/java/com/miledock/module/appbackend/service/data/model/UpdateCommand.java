package com.miledock.module.appbackend.service.data.model;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 数据更新命令，只包含白名单字段的补丁与明确的记录 ID 列表。 */
public final class UpdateCommand {
    private final Map<String, JsonNode> patch = new LinkedHashMap<>();
    private final List<Long> ids = new ArrayList<>();

    public UpdateCommand set(String field, JsonNode value) {
        patch.put(field, value);
        return this;
    }

    public UpdateCommand ids(List<Long> recordIds) {
        ids.clear();
        ids.addAll(recordIds);
        return this;
    }

    public Map<String, JsonNode> patch() {
        return patch;
    }

    public List<Long> ids() {
        return ids;
    }
}
