package com.contest.guanxiangplant.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.contest.guanxiangplant.entity.User;
import com.contest.guanxiangplant.mapper.UserMapper;
import com.contest.guanxiangplant.utils.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/account")
@RequiredArgsConstructor
public class AccountController {

    private final UserMapper userMapper;


    private Long parseUserId(String userIdStr) {
        if (userIdStr == null || userIdStr.trim().isEmpty()) return null;
        try {
            return Long.parseLong(userIdStr.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 获取账户信息
     */
    @GetMapping("/info")
    public Result getInfo(@RequestHeader(value = "X-User-Id", required = false) String userIdStr) {
        Long userId = parseUserId(userIdStr);
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            return Result.error(404, "用户不存在");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("nickname", user.getNickname() != null ? user.getNickname() : "");
        data.put("realName", "");
        data.put("gender", user.getGender() != null ? user.getGender() : 0);
        data.put("phone", user.getPhone() != null ? user.getPhone() : "");
        data.put("avatar", user.getAvatar() != null ? user.getAvatar() : "");
        return Result.success(data);
    }

    /**
     * 修改个人资料（昵称、性别）
     */
    @PostMapping("/profile/update")
    public Result updateProfile(@RequestBody Map<String, Object> params,
                                @RequestHeader(value = "X-User-Id", required = false) String userIdStr) {
        Long userId = parseUserId(userIdStr);
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            return Result.error(404, "用户不存在");
        }
        String nickname = (String) params.get("nickname");
        Integer gender = params.get("gender") != null ? ((Number) params.get("gender")).intValue() : null;
        if (nickname != null && !nickname.trim().isEmpty()) {
            user.setNickname(nickname);
        }
        if (gender != null) {
            user.setGender(gender);
        }
        user.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);
        return Result.success(Map.of("message", "资料已更新"));
    }

    /**
     * 发送验证码
     */
    @PostMapping("/sms/send")
    public Result sendSms(@RequestBody Map<String, String> params) {
        String phone = params.get("phone");
        if (phone == null || phone.trim().isEmpty()) {
            return Result.error(400, "手机号不能为空");
        }
        if (!phone.matches("^1[3-9]\\d{9}$")) {
            return Result.error(400, "手机号格式不正确");
        }
        String code = "123456";  // 演示固定验证码

        return Result.success(Map.of("code", code, "msg", "验证码已发送"));
    }

    /**
     * 修改手机号
     */
    @PostMapping("/phone/change")
    public Result changePhone(@RequestBody Map<String, String> params,
                              @RequestHeader(value = "X-User-Id", required = false) String userIdStr) {
        Long userId = parseUserId(userIdStr);
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        String phone = params.get("phone");
        String code = params.get("code");
        if (phone == null || !phone.matches("^1[3-9]\\d{9}$")) {
            return Result.error(400, "手机号格式不正确");
        }

        if (code == null || !code.matches("^\\d{6}$")) {
            return Result.error(400, "请输入6位验证码");
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            return Result.error(404, "用户不存在");
        }
        user.setPhone(phone);
        user.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);
        return Result.success(Map.of("success", true, "message", "手机号修改成功"));
    }

    /**
     * 修改登录密码
     */
    @PostMapping("/password/change")
    public Result changePassword(@RequestBody Map<String, String> params,
                                 @RequestHeader(value = "X-User-Id", required = false) String userIdStr) {
        Long userId = parseUserId(userIdStr);
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        String oldPwd = params.get("oldPwd");
        String newPwd = params.get("newPwd");
        if (oldPwd == null || oldPwd.trim().isEmpty()) {
            return Result.error(400, "原密码不能为空");
        }
        if (newPwd == null || newPwd.length() < 8 || newPwd.length() > 16) {
            return Result.error(400, "新密码需为8-16位字符");
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            return Result.error(404, "用户不存在");
        }
        if (!oldPwd.equals(user.getPassword())) {
            return Result.error(400, "原密码错误");
        }
        user.setPassword(newPwd);
        user.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);
        return Result.success(Map.of("success", true, "message", "密码修改成功"));
    }
}
