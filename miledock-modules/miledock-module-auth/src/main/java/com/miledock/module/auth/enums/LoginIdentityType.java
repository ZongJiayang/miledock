package com.miledock.module.auth.enums;

import java.util.Locale;
import java.util.regex.Pattern;

/** 登录标识类型及可信绑定与登录解析所共用的格式。 */
public enum LoginIdentityType {
    USERNAME(Pattern.compile("[a-zA-Z0-9_.-]{3,64}")),
    EMAIL(Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")),
    PHONE(Pattern.compile("\\+[1-9][0-9]{7,14}")),
    OPEN_ID(Pattern.compile("[A-Za-z0-9_.:@-]+"));

    private final Pattern format;

    LoginIdentityType(Pattern format) {
        this.format = format;
    }

    /** 返回规范化后的标识，格式无效时返回空。 */
    public String normalize(String value) {
        if (value == null || value.length() > 256 || !format.matcher(value).matches()) {
            return null;
        }
        return this == EMAIL ? value.toLowerCase(Locale.ROOT) : value;
    }

    /** 短信和邮件验证码可使用的标识类型。 */
    public boolean supportsCode() {
        return this == EMAIL || this == PHONE;
    }
}
