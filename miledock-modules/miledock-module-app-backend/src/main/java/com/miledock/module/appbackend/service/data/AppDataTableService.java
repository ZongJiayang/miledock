package com.miledock.module.appbackend.service.data;

import com.miledock.module.appbackend.controller.client.data.vo.AppDataTableImportReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataTableRespVO;
import com.miledock.module.appbackend.dal.dataobject.AppDataTableDO;

import java.util.List;

/** 虚拟表管理服务：Schema 导入校验、兼容变更、索引回填与 TEST 数据清理。 */
public interface AppDataTableService {
    /** 查询当前账号应用下的虚拟表列表。 */
    List<AppDataTableRespVO> list(String centerCode);

    /** 查询单个虚拟表的 Schema、索引与 TEST/PROD 数据量。 */
    AppDataTableRespVO get(String centerCode, String tableCode);

    /** 导入或更新虚拟表 Schema，返回最新定义。 */
    AppDataTableRespVO importSchema(AppDataTableImportReqVO request);

    /** 清空指定表 TEST 数据并返回清理记录数。 */
    int clearTest(String centerCode, String tableCode);

    /** 按应用与表编码读取启用虚拟表，不存在时抛出错误。 */
    AppDataTableDO requireEnabledTable(long appId, String tableCode);
}
