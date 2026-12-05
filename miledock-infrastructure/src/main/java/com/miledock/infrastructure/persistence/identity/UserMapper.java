package com.miledock.infrastructure.persistence.identity;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.miledock.domain.identity.model.UserStatus;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 主键查询复用 MyBatis-Plus；自定义写操作在 Mapper XML 中执行，并返回受影响行数。 */
@Mapper
public interface UserMapper extends BaseMapper<UserRow> {
    int insertNew(@Param("id") String id, @Param("username") String username,
                  @Param("displayName") String displayName, @Param("status") UserStatus status,
                  @Param("version") long version);

    int saveVersion(@Param("id") String id, @Param("status") UserStatus status,
                    @Param("version") long version);
}
