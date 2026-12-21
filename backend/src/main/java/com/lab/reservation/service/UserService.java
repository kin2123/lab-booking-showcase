package com.lab.reservation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.reservation.common.ApiException;
import com.lab.reservation.common.PageResponse;
import com.lab.reservation.dto.AuthDtos.UserCreateRequest;
import com.lab.reservation.dto.AuthDtos.UserDto;
import com.lab.reservation.entity.User;
import com.lab.reservation.mapper.UserMapper;
import com.lab.reservation.security.PasswordService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class UserService {

    /** 账号状态白名单：与 JwtAuthenticationFilter 的 "active" 判断、前端下拉项保持一致。 */
    private static final Set<String> VALID_STATUS = Set.of("active", "disabled");
    /** 角色白名单：与 AuthDtos 的 @Pattern、BookingService 的小时上限表保持一致。 */
    private static final Set<String> VALID_ROLE = Set.of("student", "teacher", "admin");

    private final UserMapper userMapper;
    private final PasswordService passwordService;

    public UserDto toDto(User user) {
        if (user == null) {
            return null;
        }
        return new UserDto(
                user.getId(), user.getUsername(), user.getRealName(), user.getRole(),
                user.getStudentNo(), user.getPhone(), user.getEmail(), user.getAvatar(),
                user.getStatus(), user.getCreatedAt());
    }

    public User findByUsername(String username) {
        return userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getUsername, username));
    }

    public PageResponse<UserDto> list(String keyword, String role, String status, int pageNo, int pageSize) {
        LambdaQueryWrapper<User> wrapper = Wrappers.lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(User::getUsername, keyword)
                    .or().like(User::getRealName, keyword)
                    .or().like(User::getStudentNo, keyword));
        }
        if (StringUtils.hasText(role)) {
            wrapper.eq(User::getRole, role);
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(User::getStatus, status);
        }
        wrapper.orderByDesc(User::getId);
        Page<User> page = userMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        return new PageResponse<>(page.getTotal(), page.getRecords().stream().map(this::toDto).toList());
    }

    @Transactional
    public UserDto create(UserCreateRequest request) {
        if (findByUsername(request.username()) != null) {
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
        return toDto(user);
    }

    @Transactional
    public void updateStatus(Long userId, String status, User admin) {
        if (!VALID_STATUS.contains(status)) {
            throw ApiException.badRequest("账号状态只能是 active 或 disabled");
        }
        if (userId.equals(admin.getId())) {
            throw ApiException.badRequest("不能禁用当前登录账号");
        }
        User user = requireUser(userId);
        user.setStatus(status);
        userMapper.updateById(user);
    }

    @Transactional
    public void resetPassword(Long userId, String newPassword, User admin) {
        if (userId.equals(admin.getId())) {
            throw ApiException.badRequest("请使用个人中心的修改密码功能");
        }
        User user = requireUser(userId);
        user.setPasswordHash(passwordService.hash(newPassword));
        user.setTokenVersion((user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1);
        userMapper.updateById(user);
    }

    @Transactional
    public void updateRole(Long userId, String role, User admin) {
        if (!VALID_ROLE.contains(role)) {
            throw ApiException.badRequest("角色只能是 student、teacher 或 admin");
        }
        if (userId.equals(admin.getId())) {
            throw ApiException.badRequest("不能修改当前登录账号的角色");
        }
        User user = requireUser(userId);
        user.setRole(role);
        userMapper.updateById(user);
    }

    public User requireUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw ApiException.notFound("用户不存在");
        }
        return user;
    }
}
