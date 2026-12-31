package com.miledock.module.appbackend.service.function;

import com.miledock.module.appbackend.controller.client.function.vo.FunctionCreateReqVO;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionRespVO;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionSaveReqVO;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionTestReqVO;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionTestRespVO;

import java.util.List;

/** 管理当前登录用户应用下的 JavaScript 草稿。 */
public interface AppFunctionService {
    /** 查询当前应用的函数摘要。 */
    List<FunctionRespVO> list(String centerCode);

    /** 查询当前应用中指定函数及其草稿源码。 */
    FunctionRespVO get(String centerCode, String functionCode);

    /** 创建新函数，本机应用首次使用时登记服务端归属。 */
    FunctionRespVO create(FunctionCreateReqVO request);

    /** 更新指定函数的草稿代码。 */
    FunctionRespVO save(FunctionSaveReqVO request);

    /** 将已保存的草稿及 JSON 参数送往隔离执行服务。 */
    FunctionTestRespVO test(FunctionTestReqVO request);
}
