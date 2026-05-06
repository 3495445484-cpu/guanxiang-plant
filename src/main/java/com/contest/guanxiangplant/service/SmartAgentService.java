package com.contest.guanxiangplant.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.contest.guanxiangplant.entity.DeviceAutoConfig;
import com.contest.guanxiangplant.mapper.DeviceAutoConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 设备自动托管配置服务
 * 仅提供数据库读写操作，不执行任何定时控制逻辑
 * （定时控制已全部迁移至 LLMAgentService，由 DeepSeek AI 统一决策）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SmartAgentService {

    private final DeviceAutoConfigMapper deviceAutoConfigMapper;

    /**
     * 设置设备自动托管状态（仅写DB，不控制硬件）
     */
    public void setDeviceAuto(Long parkId, String deviceKey, boolean enabled, Double threshold) {
        LambdaQueryWrapper<DeviceAutoConfig> q = new LambdaQueryWrapper<DeviceAutoConfig>()
                .eq(DeviceAutoConfig::getParkId, parkId)
                .eq(DeviceAutoConfig::getDeviceKey, deviceKey);
        DeviceAutoConfig existing = deviceAutoConfigMapper.selectOne(q);

        if (existing != null) {
            existing.setAutoEnabled(enabled);
            existing.setThreshold(threshold);
            existing.setUpdateTime(LocalDateTime.now());
            deviceAutoConfigMapper.updateById(existing);
        } else {
            DeviceAutoConfig config = new DeviceAutoConfig();
            config.setParkId(parkId);
            config.setDeviceKey(deviceKey);
            config.setAutoEnabled(enabled);
            config.setThreshold(threshold);
            config.setCreateTime(LocalDateTime.now());
            config.setUpdateTime(LocalDateTime.now());
            deviceAutoConfigMapper.insert(config);
        }

        log.info("[SmartAgent] 设置托管状态 parkId={} device={} enabled={}", parkId, deviceKey, enabled);
    }

    /**
     * 同步所有设备托管状态
     * 当 Agent 开启时，所有设备自动开启托管；关闭时全部退出托管
     */
    public void setAllDevicesAuto(Long parkId, boolean enabled) {
        String[] deviceKeys = {"irrigation", "nutrient", "ventilation", "light"};
        for (String key : deviceKeys) {
            setDeviceAuto(parkId, key, enabled, null);
        }
    }

    /**
     * 获取园区所有设备托管配置
     */
    public List<DeviceAutoConfig> getConfigsByPark(Long parkId) {
        return deviceAutoConfigMapper.selectList(
                new LambdaQueryWrapper<DeviceAutoConfig>().eq(DeviceAutoConfig::getParkId, parkId)
        );
    }
}