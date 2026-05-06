package com.contest.guanxiangplant.service;

import com.contest.guanxiangplant.entity.Park;

import java.util.List;

public interface ParkService {

    List<Park> getByUserId(Long userId);

    List<Park> getAll();

    Park getById(Long id);

    Park getByName(String name, Long userId);

    Park add(Park park);

    Park update(Park park);

    void delete(Long id);

    void batchDelete(List<Long> ids);
}
