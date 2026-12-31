package com.miledock.module.appbackend.dal.mapper;

import com.miledock.module.appbackend.dal.dataobject.AppDataEndpointDO;
import com.miledock.module.appbackend.dal.dataobject.AppDataEndpointVersionDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 声明式接口定义与发布版本数据访问。 */
@Mapper
public interface AppDataEndpointMapper {
    /** 查询应用下的接口列表。 */
    List<AppDataEndpointDO> list(@Param("appId") long appId);

    /** 按主键查询属于指定应用的接口。 */
    AppDataEndpointDO findById(@Param("appId") long appId, @Param("id") long id);

    /** 按接口标识查询属于指定应用的接口。 */
    AppDataEndpointDO findByCode(@Param("appId") long appId, @Param("endpointCode") String endpointCode);

    /** 加行锁查询接口，发布与禁用时使用。 */
    AppDataEndpointDO lockById(@Param("appId") long appId, @Param("id") long id);

    /** 新增接口草稿并返回主键。 */
    Long insert(@Param("appId") long appId, @Param("tableId") long tableId,
                @Param("endpointCode") String endpointCode, @Param("name") String name,
                @Param("op") String op, @Param("draftConfig") String draftConfig,
                @Param("operator") long operator);

    /** 更新草稿配置。 */
    int updateDraft(@Param("appId") long appId, @Param("id") long id, @Param("tableId") long tableId,
                    @Param("name") String name, @Param("op") String op,
                    @Param("draftConfig") String draftConfig, @Param("operator") long operator);

    /** 新增不可变发布快照并返回主键。 */
    Long insertVersion(@Param("endpointId") long endpointId, @Param("version") int version,
                       @Param("schemaVersion") int schemaVersion, @Param("configJson") String configJson,
                       @Param("operator") long operator);

    /** 查询接口的发布历史。 */
    List<AppDataEndpointVersionDO> listVersions(@Param("endpointId") long endpointId);

    /** 按接口与版本号查询发布快照。 */
    AppDataEndpointVersionDO findVersion(@Param("endpointId") long endpointId, @Param("version") int version);

    /** 更新当前发布版本与状态。 */
    int updatePublished(@Param("appId") long appId, @Param("id") long id,
                        @Param("publishedVersion") Integer publishedVersion, @Param("status") String status,
                        @Param("operator") long operator);

    /** 统计接口发布历史的最大版本号，无历史时返回 0。 */
    int maxVersion(@Param("endpointId") long endpointId);
}
