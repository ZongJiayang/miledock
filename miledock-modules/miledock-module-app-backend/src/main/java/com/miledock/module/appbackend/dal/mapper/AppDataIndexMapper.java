package com.miledock.module.appbackend.dal.mapper;

import com.miledock.module.appbackend.dal.dataobject.AppDataIndexDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 类型化索引数据访问，更新和删除时物理清理索引行以保持唯一约束与业务数据一致。 */
@Mapper
public interface AppDataIndexMapper {
    /** 批量写入索引行，审计字段由 SQL 填充。 */
    int insertBatch(@Param("rows") List<AppDataIndexDO> rows, @Param("operator") long operator);

    /** 清理指定记录的全部索引行。 */
    int deleteByRecordIds(@Param("recordIds") List<Long> recordIds);

    /** 清理指定表环境下的全部索引行。 */
    int deleteByTableEnv(@Param("tableId") long tableId, @Param("env") String env);
}
