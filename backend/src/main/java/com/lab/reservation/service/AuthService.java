package com.lab.reservation.service;

import com.lab.reservation.common.ApiException;
import com.lab.reservation.dto.AuthDtos.LoginRequest;
import com.lab.reservation.dto.AuthDtos.PasswordChangeRequest;
import com.lab.reservation.dto.AuthDtos.ProfileUpdateRequest;
import com.lab.reservation.dto.AuthDtos.RegisterRequest;
import com.lab.reservation.dto.AuthDtos.TokenDto;
import com.lab.reservation.dto.AuthDtos.UserDto;
import com.lab.reservation.entity.User;
import com.lab.reservation.mapper.UserMapper;
import com.lab.reservation.security.JwtService;
import com.lab.reservation.security.PasswordService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final UserService userService;
    private final PasswordService passwordService;
    private final JwtService jwtService;

    @Transactional
    public TokenDto register(RegisterRequest request) {
        if (userService.findByUsername(request.username()) != null) {
            throw ApiException.badRequest("用户名已存在");
        }
        User user = new User();
        user.setUsername(request.username());
        user.setPasswordHash(passwordService.hash(request.password()));
        user.setRealName(request.realName());
        user.setRole(StringUtils.hasText(request.role()) ? request.role() : "student");
        user.setStudentNo(request.studentNo());
        user.setPhone(request.phone());
        user.setStatus("active");
        user.setTokenVersion(0);
        userMapper.insert(user);
        return tokenFor(user);
    }

    public TokenDto login(LoginRequest request) {
        User user = userService.findByUsername(request.username());
        if (user == null || !passwordService.verify(request.password(), user.getPasswordHash())) {
            throw ApiException.badRequest("用户名或密码错误");
        }
        if (!"active".equals(user.getStatus())) {
            throw ApiException.forbidden("账号已被禁用，请联系管理员");
        }
        return tokenFor(user);
    }

    public UserDto me(User user) {
        return userService.toDto(userService.requireUser(user.getId()));
    }

    @Transactional
    public UserDto updateProfile(User current, ProfileUpdateRequest request) {
        User user = userService.requireUser(current.getId());
        if (request.realName() != null) {
            if (!StringUtils.hasText(request.realName())) {
                throw ApiException.badRequest("真实姓名不能为空");
            }
            user.setRealName(request.realName());
        }
        if (request.phone() != null) {
            user.setPhone(request.phone());
        }
        if (request.email() != null) {
            user.setEmail(request.email());
        }
        userMapper.updateById(user);
        return userService.toDto(user);
    }

    @Transactional
    public Map<String, Object> changePassword(User current, PasswordChangeRequest request) {
        User user = userService.requireUser(current.getId());
        if (!passwordService.verify(request.oldPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("原密码错误");
        }
        user.setPasswordHash(passwordService.hash(request.newPassword()));
        user.setTokenVersion((user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1);
        userMapper.updateById(user);
        String token = jwtService.createToken(user.getId(), user.getRole(), user.getTokenVersion());
        return Map.of("message", "密码修改成功", "access_token", token);
    }

    /**
     * 注销当前令牌。
     *
     * <p>JWT 本身无法撤销，因此把用户的 tokenVersion 自增：JwtAuthenticationFilter 每次请求
     * 都会比对数据库里的版本号，旧令牌当场失效。这与修改密码、管理员重置密码用的是同一套机制。</p>
     */
    @Transactional
    public void logout(User current) {
        User user = userService.requireUser(current.getId());
        user.setTokenVersion((user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1);
        userMapper.updateById(user);
    }

    private TokenDto tokenFor(User user) {
        String token = jwtService.createToken(user.getId(), user.getRole(),
                user.getTokenVersion() == null ? 0 : user.getTokenVersion());
        return new TokenDto(token, "bearer", userService.toDto(user));
    }
}
