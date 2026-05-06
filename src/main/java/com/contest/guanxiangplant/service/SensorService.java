package com.contest.guanxiangplant.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.contest.guanxiangplant.entity.SensorData;

public interface SensorService extends IService<SensorData> {
    
    /** 上传传感器数据 */
    void uploadData(SensorData sensorData);
    
    /** 获取最新数据 */
    SensorData getLatestByDeviceId(String deviceId);
    
    /** 获取历史记录（分页） */
    Page<SensorData> getHistoryByDeviceId(String deviceId, int pageNum, int pageSize);

    /** 按园区ID获取最新数据 */
    SensorData getLatestByParkId(Long parkId);

    /** 按园区ID获取历史记录（分页） */
    Page<SensorData> getHistoryByParkId(Long parkId, int pageNum, int pageSize);
}
