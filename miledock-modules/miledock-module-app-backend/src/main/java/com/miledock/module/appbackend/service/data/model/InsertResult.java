package com.miledock.module.appbackend.service.data.model;

import java.util.List;

/** 批量新增结果，记录 ID 以字符串返回避免前端精度丢失。 */
public record InsertResult(int insertedCount, List<String> ids) {}
