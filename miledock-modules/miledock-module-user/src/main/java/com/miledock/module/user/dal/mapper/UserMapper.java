package com.miledock.module.user.dal.mapper;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.user.controller.admin.user.vo.UserPageReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserRespVO;
import com.miledock.module.user.dal.dataobject.UserDO;

import org.apache.ibatis.annotations.*;

/** 用户数据访问。 */
public interface UserMapper extends BaseMapperX<UserDO> {
    Page<UserRespVO> search(Page<UserRespVO> page, @Param("q") UserPageReqVO q);

    UserRespVO details(long id);

    @Select("SELECT id FROM sys_user WHERE id=#{id} AND NOT deleted FOR UPDATE")
    Long lock(long id);
}
