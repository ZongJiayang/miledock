package com.miledock.module.appbackend.service.data.model;

import com.miledock.module.appbackend.enums.IndexValueType;

/** 标量索引定义元数据。 */
public record IndexDef(String code, String field, IndexValueType type) {}
