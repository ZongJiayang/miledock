package com.miledock.framework.common.constant;

import com.miledock.framework.common.exception.ErrorCode;

/** 全局错误码。 */
public interface GlobalErrorCodeConstants {
    ErrorCode HTTP_400 = new ErrorCode(400, "请求参数错误");
    ErrorCode HTTP_401 = new ErrorCode(401, "请先登录");
    ErrorCode HTTP_403 = new ErrorCode(403, "无权执行此操作");
    ErrorCode HTTP_404 = new ErrorCode(404, "资源不存在");
    ErrorCode HTTP_405 = new ErrorCode(405, "请求方法错误");
    ErrorCode HTTP_409 = new ErrorCode(409, "数据冲突");
    ErrorCode HTTP_413 = new ErrorCode(413, "上传内容超过大小限制");
    ErrorCode HTTP_415 = new ErrorCode(415, "不支持的媒体类型");
    ErrorCode HTTP_500 = new ErrorCode(500, "服务内部错误");
}
