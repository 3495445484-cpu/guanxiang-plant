package com.contest.guanxiangplant.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.contest.guanxiangplant.entity.User;
import com.contest.guanxiangplant.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;

    /**
     * 注册
     */
    public Map<String, Object> register(String phone, String password, String nickname) {
        // 检查手机号是否已存在
        User existUser = userMapper.selectOne(
                new QueryWrapper<User>().eq("phone", phone)
        );
        if (existUser != null) {
            return Map.of("code", 400, "msg", "该手机号已注册");
        }

        // 创建用户
        User user = new User();
        user.setOpenid("mock_" + UUID.randomUUID().toString().substring(0, 8));
        user.setNickname((nickname != null && !nickname.isEmpty()) ? nickname : phone);
        user.setPhone(phone);
        user.setPassword(password); // 演示用，实际要加密
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());
        userMapper.insert(user);

        String token = "token_" + UUID.randomUUID().toString();
        return Map.of("code", 200, "msg", "注册成功", "data", Map.of("token", token, "userId", user.getId()));
    }

    /**
     * 登录（支持用户名或手机号登录）
     */
    public Map<String, Object> login(String username, String password) {
        User user = null;
        if (username != null && username.length() == 11) {
            // 手机号登录
            user = userMapper.selectOne(
                    new QueryWrapper<User>()
                            .eq("phone", username)
                            .eq("password", password)
            );
        } else {
            // 用户名登录
            user = userMapper.selectOne(
                    new QueryWrapper<User>()
                            .eq("nickname", username)
                            .eq("password", password)
            );
        }

        if (user == null) {
            return Map.of("code", 401, "msg", "用户名或密码错误");
        }

        String token = "token_" + UUID.randomUUID().toString();
        return Map.of(
                "code", 200,
                "msg", "登录成功",
                "data", Map.of(
                        "token", token,
                        "userId", user.getId(),
                        "nickname", user.getNickname() != null ? user.getNickname() : user.getPhone()
                )
        );
    }

    /**
     * 短信验证码登录
     */
    public Map<String, Object> smsLogin(String phone, String code) {
        if (code == null || !code.equals("123456")) {
            return Map.of("code", 400, "msg", "验证码错误");
        }
        // 查找用户，不存在则自动注册
        User user = userMapper.selectOne(
                new QueryWrapper<User>().eq("phone", phone)
        );
        if (user == null) {
            user = new User();
            user.setOpenid("mock_" + UUID.randomUUID().toString().substring(0, 8));
            user.setNickname("用户" + phone.substring(phone.length() - 4));
            user.setPhone(phone);
            user.setPassword("123456");
            user.setCreateTime(LocalDateTime.now());
            user.setUpdateTime(LocalDateTime.now());
            userMapper.insert(user);
        }
        String token = "token_" + UUID.randomUUID().toString();
        return Map.of(
                "code", 200,
                "msg", "登录成功",
                "data", Map.of(
                        "token", token,
                        "userId", user.getId(),
                        "nickname", user.getNickname() != null ? user.getNickname() : user.getPhone()
                )
        );
    }

    /**
     * 重置密码（演示模式，支持用户名或手机号）
     */
    public Map<String, Object> resetPassword(String identifier, String newPassword) {
        User user = null;
        if (identifier != null && identifier.length() == 11) {
            // 按手机号查找
            user = userMapper.selectOne(
                    new QueryWrapper<User>().eq("phone", identifier)
            );
        } else {
            // 按用户名查找
            user = userMapper.selectOne(
                    new QueryWrapper<User>().eq("nickname", identifier)
            );
        }

        if (user == null) {
            return Map.of("code", 404, "msg", "用户不存在");
        }

        user.setPassword(newPassword);
        user.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);

        return Map.of("code", 200, "msg", "密码重置成功，请重新登录");
    }
}
