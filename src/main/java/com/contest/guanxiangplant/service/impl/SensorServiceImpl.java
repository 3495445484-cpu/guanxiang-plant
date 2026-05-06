package com.contest.guanxiangplant.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.contest.guanxiangplant.entity.SensorData;
import com.contest.guanxiangplant.mapper.SensorDataMapper;
import com.contest.guanxiangplant.service.SensorService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class SensorServiceImpl extends ServiceImpl<SensorDataMapper, SensorData> implements SensorService {
    
    @Override
    public void uploadData(SensorData sensorData) {
        if (sensorData.getRecordedAt() == null) {
            sensorData.setRecordedAt(LocalDateTime.now());
        }
        this.save(sensorData);
    }
    
    @Override
    public SensorData getLatestByDeviceId(String deviceId) {
        LambdaQueryWrapper<SensorData> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SensorData::getDeviceId, deviceId)
               .orderByDesc(SensorData::getRecordedAt)
               .last("LIMIT 1");
        return this.getOne(wrapper);
    }
    
    @Override
    public Page<SensorData> getHistoryByDeviceId(String deviceId, int pageNum, int pageSize) {
        LambdaQueryWrapper<SensorData> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SensorData::getDeviceId, deviceId)
               .orderByDesc(SensorData::getRecordedAt);
        Page<SensorData> page = new Page<>(pageNum, pageSize);
        return this.page(page, wrapper);
    }

    @Override
    public SensorData getLatestByParkId(Long parkId) {
        LambdaQueryWrapper<SensorData> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SensorData::getParkId, parkId)
               .orderByDesc(SensorData::getRecordedAt)
               .last("LIMIT 1");
        return this.getOne(wrapper);
    }

    @Override
    public Page<SensorData> getHistoryByParkId(Long parkId, int pageNum, int pageSize) {
        LambdaQueryWrapper<SensorData> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SensorData::getParkId, parkId)
               .orderByDesc(SensorData::getRecordedAt);
        Page<SensorData> page = new Page<>(pageNum, pageSize);
        return this.page(page, wrapper);
    }
}
