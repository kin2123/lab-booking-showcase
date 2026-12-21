package com.lab.reservation.security;

import com.lab.reservation.common.ApiException;
import com.lab.reservation.entity.User;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentUser {

    public User require() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof User user)) {
            throw ApiException.unauthorized("请先登录");
        }
        return user;
    }

    public User requireAdmin() {
        User user = require();
        if (!"admin".equals(user.getRole())) {
            throw ApiException.forbidden("需要管理员权限");
        }
        return user;
    }
}
