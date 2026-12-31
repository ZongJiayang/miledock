package com.miledock.module.appbackend.service.data.model;

import java.util.List;

/** 数据删除命令，必须明确指定记录 ID 列表，不允许空条件删除。 */
public record DeleteCommand(List<Long> ids) {}
