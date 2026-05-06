package com.contest.guanxiangplant.controller;

import com.contest.guanxiangplant.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /**
     * 注册
     */
    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody Map<String, String> params) {
        String phone = params.get("phone");
        String password = params.get("password");
        String nickname = params.get("nickname");
        if (phone == null || password == null) {
            return Map.of("code", 400, "msg", "手机号和密码不能为空");
        }
        return authService.register(phone, password, nickname);
    }

    /**
     * 登录
     */
    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> params) {
        String username = params.get("username");
        String password = params.get("password");
        if (username == null || password == null) {
            return Map.of("code", 400, "msg", "用户名和密码不能为空");
        }
        return authService.login(username, password);
    }

    /**
     * 发送验证码（演示模式：直接返回成功）
     */
    @PostMapping("/send-code")
    public Map<String, Object> sendCode(@RequestBody Map<String, String> params) {
        String phone = params.get("phone");
        if (phone == null || phone.length() != 11) {
            return Map.of("code", 400, "msg", "手机号格式错误");
        }
        return Map.of("code", 200, "msg", "验证码已发送", "data", Map.of("code", "123456"));
    }

    /**
     * 短信验证码登录
     */
    @PostMapping("/sms-login")
    public Map<String, Object> smsLogin(@RequestBody Map<String, String> params) {
        String phone = params.get("phone");
        String code = params.get("code");
        if (phone == null || phone.length() != 11) {
            return Map.of("code", 400, "msg", "手机号格式错误");
        }
        if (code == null) {
            return Map.of("code", 400, "msg", "验证码不能为空");
        }
        return authService.smsLogin(phone, code);
    }

    /**
     * 忘记密码（演示模式：直接重置）
     */
    @PostMapping("/forgot-password")
    public Map<String, Object> forgotPassword(@RequestBody Map<String, String> params) {
        String phone = params.get("phone");
        String newPassword = params.get("newPassword");
        if (phone == null || newPassword == null) {
            return Map.of("code", 400, "msg", "手机号和新密码不能为空");
        }
        return authService.resetPassword(phone, newPassword);
    }
}