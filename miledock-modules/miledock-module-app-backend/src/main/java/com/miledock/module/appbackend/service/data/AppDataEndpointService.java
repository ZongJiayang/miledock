package com.miledock.module.appbackend.service.data;

import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointRollbackReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointSaveReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointTestReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointTestRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointVersionRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointsStateRespVO;

import java.util.List;

/** 声明式接口配置管理：草稿、TEST 调试、发布、历史、回滚与禁用。 */
public interface AppDataEndpointService {
    /** 查询应用下的接口列表。 */
    List<AppDataEndpointRespVO> list(String centerCode);

    /** 查询单个接口草稿与发布状态。 */
    AppDataEndpointRespVO get(String centerCode, String endpointCode);

    /** 创建或更新接口草稿，草稿变更不影响已发布版本。 */
    AppDataEndpointRespVO save(AppDataEndpointSaveReqVO request);

    /** 使用 TEST 环境执行接口草稿并返回结构化结果。 */
    AppDataEndpointTestRespVO test(AppDataEndpointTestReqVO request);

    /** 校验草稿并发布为不可变新版本。 */
    AppDataEndpointRespVO publish(String centerCode, String endpointCode);

    /** 查询接口发布历史。 */
    List<AppDataEndpointVersionRespVO> versions(String centerCode, String endpointCode);

    /** 基于历史版本复制为新的发布版本，不删除历史。 */
    AppDataEndpointRespVO rollback(AppDataEndpointRollbackReqVO request);

    /** 禁用接口，禁用后 HTML 不能调用。 */
    AppDataEndpointRespVO disable(String centerCode, String endpointCode);

    /** 查询应用接口调用总开关状态与接口计数。 */
    AppDataEndpointsStateRespVO state(String centerCode);

    /** 一键启用：总开关打开，并将尚无发布版的草稿接口全部发布为正式版本。 */
    AppDataEndpointsStateRespVO enableAll(String centerCode);

    /** 切换总开关并返回最新状态；关闭时不再重复发布草稿。 */
    AppDataEndpointsStateRespVO toggle(String centerCode, boolean enabled);
}
