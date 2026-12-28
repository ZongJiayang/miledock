package com.miledock.module.auth.dal.mapper;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.auth.dal.dataobject.AppDO;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 应用登记的数据访问。 */
@Mapper
public interface AppMapper extends BaseMapperX<AppDO> {
    AppDO lockById(long id);

    int updateDetails(@Param("id") long id, @Param("name") String name,
                      @Param("description") String description, @Param("actor") Long actor);

    void updateStatus(@Param("id") long id, @Param("status") CommonStatusEnum status, @Param("actor") Long actor);

    void revokeSessions(@Param("appId") long appId, @Param("actor") Long actor);
}
