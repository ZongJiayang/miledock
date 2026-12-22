package com.miledock.infrastructure.persistence.account;

import com.miledock.domain.account.AccountRepository;
import org.apache.ibatis.annotations.Mapper;

/** 由同名 XML 实现平台账号仓储，沿用项目编译时保留的方法参数名绑定参数。 */
@Mapper
public interface AccountMapper extends AccountRepository {}
