package com.miledock.infrastructure.persistence.identity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.domain.identity.model.User;
import com.miledock.domain.identity.model.UserStatus;
import java.util.UUID;

/** 用户表的行映射。主键使用领域层分配的 UUID，读取时连同版本号一起还原为领域对象。 */
@TableName("md_user")
public class UserRow {
    @TableId(type = IdType.INPUT)
    public String id;
    public String username;
    public String displayName;
    public UserStatus status;
    public long version;

    User toDomain() {
        return User.restore(UUID.fromString(id), username, displayName, status, version);
    }
}
