package com.miledock.module.user.mapper;

import com.miledock.common.pojo.PageParam;
import com.miledock.common.pojo.PageResult;
import com.miledock.framework.mybatis.BaseMapperX;
import com.miledock.framework.mybatis.LambdaQueryWrapperX;
import com.miledock.module.user.domain.query.UserQuery;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapperX<UserDO> {
    default PageResult<UserDO> selectPage(PageParam page, UserQuery query) {
        return selectPage(page, new LambdaQueryWrapperX<UserDO>()
                .likeIfPresent(UserDO::getUsername, query.username())
                .eqIfPresent(UserDO::getStatus, query.status())
                .orderByAsc(UserDO::getUsername, UserDO::getId));
    }
}
