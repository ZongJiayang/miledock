package com.miledock.module.appbackend.dal.mapper;

import com.miledock.module.appbackend.dal.dataobject.AppDataTableDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 应用虚拟表定义数据访问，所有查询按所属应用隔离并排除逻辑删除。 */
@Mapper
public interface AppDataTableMapper {
    /** 按当前账号与应用中心编码定位已启用应用，不存在时返回 null。 */
    Long findApplicationId(@Param("ownerId") long ownerId, @Param("centerCode") String centerCode);

    /** 按当前账号与作品编码读取应用状态，不存在或已删除时返回 null。 */
    ApplicationState findApplicationState(@Param("ownerId") long ownerId, @Param("appCode") String appCode);

    /** 按当前账号与应用中心编码读取应用状态，不存在或已删除时返回 null。 */
    ApplicationState findApplicationStateByCenter(@Param("ownerId") long ownerId,
                                                  @Param("centerCode") String centerCode);

    /** 更新应用接口调用总开关，暂停期间 HTML 调用立即被拒绝。 */
    int updateEndpointsEnabled(@Param("appId") long appId, @Param("enabled") boolean enabled,
                               @Param("operator") long operator);

    /** 按当前账号登记应用，已存在时复用原记录。 */
    Long ensureApplication(@Param("ownerId") long ownerId, @Param("centerCode") String centerCode,
                           @Param("appCode") String appCode, @Param("name") String name);

    /** 查询应用下的虚拟表列表。 */
    List<AppDataTableDO> list(@Param("appId") long appId);

    /** 按主键查询属于指定应用的虚拟表。 */
    AppDataTableDO get(@Param("appId") long appId, @Param("id") long id);

    /** 按表标识查询属于指定应用的虚拟表。 */
    AppDataTableDO findByCode(@Param("appId") long appId, @Param("tableCode") String tableCode);

    /** 加行锁查询虚拟表，导入 Schema 与回填索引时固定表定义。 */
    AppDataTableDO lock(@Param("appId") long appId, @Param("id") long id);

    /** 统计应用下未删除的虚拟表数量。 */
    int countByApp(@Param("appId") long appId);

    /** 新增虚拟表并返回主键。 */
    Long insert(@Param("appId") long appId, @Param("tableCode") String tableCode, @Param("name") String name,
                @Param("schemaJson") String schemaJson, @Param("indexDefs") String indexDefs,
                @Param("operator") long operator);

    /** 更新虚拟表 Schema 并递增版本号。 */
    int updateSchema(@Param("appId") long appId, @Param("id") long id, @Param("name") String name,
                     @Param("schemaJson") String schemaJson, @Param("indexDefs") String indexDefs,
                     @Param("operator") long operator);

    /** 应用归属、启用状态与接口调用总开关快照。 */
    record ApplicationState(long appId, String status, boolean endpointsEnabled) {}
}
