package com.contest.guanxiangplant.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.contest.guanxiangplant.entity.SensorData;
import com.contest.guanxiangplant.service.OneNetFetchService;
import com.contest.guanxiangplant.service.SensorService;
import com.contest.guanxiangplant.utils.Result;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/sensor")
public class SensorController {

    @Autowired
    private SensorService sensorService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OneNetFetchService oneNetFetchService;

    /**
     * 上传传感器数据
     * body 可传 parkId（优先）或 deviceId
     */
    @PostMapping("/upload")
    public Result upload(@RequestBody SensorData sensorData) {
        if ((sensorData.getDeviceId() == null || sensorData.getDeviceId().isEmpty())
                && sensorData.getParkId() != null) {
            sensorData.setDeviceId("park_" + sensorData.getParkId());
        }
        sensorService.uploadData(sensorData);
        return Result.success();
    }

    /**
     * 按园区ID获取最新数据
     */
    @GetMapping("/latest/park/{parkId}")
    public Result getLatestByPark(@PathVariable Long parkId) {
        SensorData data = sensorService.getLatestByParkId(parkId);
        return Result.success(data != null ? data : new SensorData());
    }

    /**
     * 按园区ID获取历史记录
     */
    @GetMapping("/history/park/{parkId}")
    public Result getHistoryByPark(
            @PathVariable Long parkId,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        Page<SensorData> page = sensorService.getHistoryByParkId(parkId, pageNum, pageSize);
        return Result.success(page);
    }

    /**
     * 获取最新数据（兼容旧 deviceId 路径）
     */
    @GetMapping("/latest/{deviceId}")
    public Result getLatest(@PathVariable String deviceId) {
        SensorData data = sensorService.getLatestByDeviceId(deviceId);
        return Result.success(data != null ? data : new SensorData());
    }

    /**
     * 获取历史记录（兼容旧 deviceId 路径）
     */
    @GetMapping("/history/{deviceId}")
    public Result getHistory(
            @PathVariable String deviceId,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        Page<SensorData> page = sensorService.getHistoryByDeviceId(deviceId, pageNum, pageSize);
        return Result.success(page);
    }

    /**
     * 向 OneNET 设备下发控制命令
     * POST /api/sensor/device/control
     * Body: { "deviceKey": "ventilation", "value": 50 }
     * deviceKey: ventilation -> fan_speed (0-100)
     */
    @PostMapping("/device/control")
    public Result deviceControl(@RequestBody Map<String, Object> params) {
        String deviceKey = params.get("deviceKey") != null ? params.get("deviceKey").toString() : "";
        int value = 0;
        if (params.get("value") != null) {
            value = Integer.parseInt(params.get("value").toString());
        }
        String identifier;
        switch (deviceKey) {
            case "ventilation" -> identifier = "fan_speed";
            case "light" -> identifier = "led";
            case "irrigation" -> identifier = "water_pump";
            default -> identifier = deviceKey;
        }
        boolean ok = oneNetFetchService.sendPropertyCommand(identifier, value);
        if (ok) {
            return Result.success(Map.of("success", true, "message", identifier + " 设置为 " + value));
        } else {
            return Result.error("命令下发失败");
        }
    }
}
