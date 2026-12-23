package com.miledock.module.user.service;

import com.miledock.common.pojo.PageParam;
import com.miledock.common.pojo.PageResult;
import com.miledock.module.user.domain.User;
import com.miledock.module.user.domain.query.UserQuery;
import java.util.UUID;

public interface UserService {
    User create(String username, String displayName);

    User getUser(UUID id);

    PageResult<User> getPage(PageParam page, UserQuery query);
}
