package com.miledock.module.user.service.impl;

import com.miledock.common.exception.BusinessException;
import com.miledock.common.exception.ErrorCode;
import com.miledock.common.pojo.PageParam;
import com.miledock.common.pojo.PageResult;
import com.miledock.module.user.domain.User;
import com.miledock.module.user.domain.query.UserQuery;
import com.miledock.module.user.mapper.UserDO;
import com.miledock.module.user.mapper.UserMapper;
import com.miledock.module.user.service.UserService;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserServiceImpl implements UserService {
    private final UserMapper mapper;

    public UserServiceImpl(UserMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public User create(String username, String displayName) {
        var user = User.create(username, displayName);
        try {
            mapper.insert(UserDO.from(user));
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(ErrorCode.CONFLICT, "用户名已存在");
        }
        return user;
    }

    @Override
    public User getUser(UUID id) {
        var row = mapper.selectById(id.toString());
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return row.toUser();
    }

    @Override
    public PageResult<User> getPage(PageParam page, UserQuery query) {
        return mapper.selectPage(page, query).map(UserDO::toUser);
    }
}
