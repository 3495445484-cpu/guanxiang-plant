package com.contest.guanxiangplant.controller;

import com.contest.guanxiangplant.entity.DeviceAutoConfig;
import com.contest.guanxiangplant.service.SmartAgentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/agent")
@RequiredArgsConstructor
public class SmartAgentController {

    private final SmartAgentService smartAgentService;

    /**
     * 设置单个设备托管状态
     * POST /api/agent/auto/config
     * body: { parkId, deviceKey, enabled, threshold }
     */
    @PostMapping("/auto/config")
    public Map<String, Object> setAutoConfig(@RequestBody Map<String, Object> body) {
        Long parkId = Long.valueOf(body.get("parkId").toString());
        String deviceKey = body.get("deviceKey").toString();
        boolean enabled = Boolean.parseBoolean(body.get("enabled").toString());
        Double threshold = body.containsKey("threshold") && body.get("threshold") != null
                ? Double.parseDouble(body.get("threshold").toString()) : null;

        smartAgentService.setDeviceAuto(parkId, deviceKey, enabled, threshold);

        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("msg", "设置成功");
        return result;
    }

    /**
     * 获取园区设备托管配置
     * GET /api/agent/auto/config/{parkId}
     */
    @GetMapping("/auto/config/{parkId}")
    public Map<String, Object> getAutoConfig(@PathVariable Long parkId) {
        List<DeviceAutoConfig> configs = smartAgentService.getConfigsByPark(parkId);

        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("msg", "success");
        result.put("data", configs);
        return result;
    }

    /**
     * 查询设备当前状态（灯/风扇开了没）
     * GET /api/agent/device/state/{parkId}/{deviceKey}
     * 注意：此接口目前无小程序调用，仅作备用 API
     */
    @GetMapping("/device/state/{parkId}/{deviceKey}")
    public Map<String, Object> getDeviceState(@PathVariable Long parkId, @PathVariable String deviceKey) {
        // 设备真实状态由硬件层/OneNET管理，此处返回缓存状态
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("data", Map.of(
                "parkId", parkId,
                "deviceKey", deviceKey,
                "state", -1,  // 0=关, 1=开, -1=未知（已移除旧的状态缓存）
                "stateText", "未知"
        ));
        return result;
    }
}
