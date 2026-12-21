package com.lab.reservation.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lab.reservation.common.ApiException;
import com.lab.reservation.dto.BusinessDtos.NotificationDto;
import com.lab.reservation.entity.Notification;
import com.lab.reservation.entity.User;
import com.lab.reservation.mapper.NotificationMapper;
import com.lab.reservation.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationMapper notificationMapper;
    private final UserMapper userMapper;

    public void send(Long userId, String title, String content, String type, Long relatedId) {
        Notification item = new Notification();
        item.setUserId(userId);
        item.setTitle(title);
        item.setContent(content);
        item.setNotifyType(type == null ? "system" : type);
        item.setRelatedId(relatedId);
        item.setIsRead(false);
        notificationMapper.insert(item);
    }

    public void notifyAdmins(String title, String content, Long relatedId) {
        List<User> admins = userMapper.selectList(Wrappers.<User>lambdaQuery()
                .eq(User::getRole, "admin").eq(User::getStatus, "active"));
        for (User admin : admins) {
            send(admin.getId(), title, content, "approval", relatedId);
        }
    }

    public List<NotificationDto> list(User user, boolean unreadOnly, int limit) {
        var wrapper = Wrappers.<Notification>lambdaQuery()
                .eq(Notification::getUserId, user.getId());
        if (unreadOnly) {
            wrapper.eq(Notification::getIsRead, false);
        }
        wrapper.orderByDesc(Notification::getCreatedAt).last("LIMIT " + Math.max(1, Math.min(limit, 100)));
        return notificationMapper.selectList(wrapper).stream().map(this::toDto).toList();
    }

    public long unreadCount(User user) {
        return notificationMapper.selectCount(Wrappers.<Notification>lambdaQuery()
                .eq(Notification::getUserId, user.getId())
                .eq(Notification::getIsRead, false));
    }

    @Transactional
    public void markRead(Long id, User user) {
        Notification item = notificationMapper.selectById(id);
        if (item == null || !item.getUserId().equals(user.getId())) {
            throw ApiException.notFound("通知不存在");
        }
        item.setIsRead(true);
        notificationMapper.updateById(item);
    }

    @Transactional
    public void markAllRead(User user) {
        notificationMapper.update(null, Wrappers.<Notification>lambdaUpdate()
                .eq(Notification::getUserId, user.getId())
                .eq(Notification::getIsRead, false)
                .set(Notification::getIsRead, true));
    }

    private NotificationDto toDto(Notification item) {
        return new NotificationDto(item.getId(), item.getTitle(), item.getContent(),
                item.getNotifyType(), item.getRelatedId(), item.getIsRead(), item.getCreatedAt());
    }
}
