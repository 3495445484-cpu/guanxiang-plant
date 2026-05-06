package com.contest.guanxiangplant.service;

import com.contest.guanxiangplant.entity.User;

public interface UserService {
    User getUserById(Long id);
    boolean updateUser(Long id, String nickname, String realName, Integer gender);
    boolean updatePhone(Long id, String phone);
    boolean updatePassword(Long id, String oldPassword, String newPassword);
}
