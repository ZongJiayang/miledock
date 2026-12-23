package com.miledock.module.auth.convert.loginlog;

import com.miledock.module.auth.controller.admin.loginlog.vo.LoginLogRespVO;
import com.miledock.module.auth.dal.dataobject.LoginLogDO;

import org.mapstruct.*;

/** 登录日志转换。 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface LoginLogConvert {
    LoginLogRespVO view(LoginLogDO obj);
}
