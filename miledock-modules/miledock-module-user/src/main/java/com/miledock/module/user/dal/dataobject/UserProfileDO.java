package com.miledock.module.user.dal.dataobject;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.miledock.framework.mybatis.dataobject.BaseDO;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/** 用户资料表实体。 */
@TableName("sys_user_profile")
@Getter
@Setter
public class UserProfileDO extends BaseDO {
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属用户 */
    private Long userId;

    /** 性别 */
    private String gender;

    /** 生日 */
    private LocalDate birthday;

    /** 简介 */
    private String introduction;

    /** 个人网站 */
    private String website;
}
