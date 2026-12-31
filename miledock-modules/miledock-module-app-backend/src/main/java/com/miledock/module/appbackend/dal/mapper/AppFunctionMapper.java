package com.miledock.module.appbackend.dal.mapper;

import com.miledock.module.appbackend.controller.client.function.vo.FunctionRespVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 按账号和应用隔离函数草稿。 */
@Mapper
public interface AppFunctionMapper {
    Long ensureApplication(@Param("ownerId") long ownerId, @Param("centerCode") String centerCode,
                           @Param("appCode") String appCode, @Param("name") String name);

    FunctionRespVO insert(@Param("appId") long appId, @Param("functionCode") String functionCode,
                          @Param("name") String name, @Param("source") String source);

    List<FunctionRespVO> list(@Param("ownerId") long ownerId, @Param("centerCode") String centerCode);

    FunctionRespVO find(@Param("ownerId") long ownerId, @Param("centerCode") String centerCode,
                       @Param("functionCode") String functionCode);

    FunctionRespVO save(@Param("ownerId") long ownerId, @Param("centerCode") String centerCode,
                       @Param("functionCode") String functionCode, @Param("source") String source);
}
