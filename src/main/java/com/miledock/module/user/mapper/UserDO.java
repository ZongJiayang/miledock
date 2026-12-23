package com.miledock.module.user.mapper;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.module.user.domain.User;
import com.miledock.module.user.domain.UserStatus;
import java.util.UUID;

@TableName("md_user")
public class UserDO {
    @TableId(type = IdType.INPUT)
    private String id;
    private String username;
    private String displayName;
    private UserStatus status;

    public static UserDO from(User user) {
        var row = new UserDO();
        row.id = user.id().toString();
        row.username = user.username();
        row.displayName = user.displayName();
        row.status = user.status();
        return row;
    }

    public User toUser() {
        return new User(UUID.fromString(id), username, displayName, status);
    }

    public String getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public UserStatus getStatus() {
        return status;
    }
}
