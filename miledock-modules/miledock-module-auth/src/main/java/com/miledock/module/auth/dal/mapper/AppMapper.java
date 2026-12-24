package com.miledock.module.auth.dal.mapper;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.auth.dal.dataobject.AppDO;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 应用登记的数据访问。 */
@Mapper
public interface AppMapper extends BaseMapperX<AppDO> {
    @Select("SELECT * FROM auth_app WHERE id = #{id} AND NOT deleted FOR UPDATE")
    AppDO lockById(long id);

    @Update("""
            UPDATE auth_app SET name = #{name}, description = #{description},
                updater = #{actor}, update_time = now()
            WHERE id = #{id} AND NOT deleted
            """)
    int updateDetails(@Param("id") long id, @Param("name") String name,
                      @Param("description") String description, @Param("actor") Long actor);

    @Update("""
            UPDATE auth_app SET status = #{status}, updater = #{actor}, update_time = now(),
                session_version = session_version + CASE WHEN #{status} = 'DISABLED' THEN 1 ELSE 0 END
            WHERE id = #{id} AND NOT deleted
            """)
    void updateStatus(@Param("id") long id, @Param("status") CommonStatusEnum status, @Param("actor") Long actor);
}
