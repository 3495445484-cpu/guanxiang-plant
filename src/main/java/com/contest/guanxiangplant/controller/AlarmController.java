package com.contest.guanxiangplant.controller;

import com.contest.guanxiangplant.utils.Result;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/alarm")
public class AlarmController {

    /**
     * 获取告警列表
     * level: warning / critical / all
     */
    @GetMapping("/list/{deviceId}")
    public Result getAlarmList(@PathVariable String deviceId,
                               @RequestParam(defaultValue = "all") String level) {
        List<Map<String, Object>> list = new ArrayList<>();

        // 警告卡片
        Map<String, Object> alert1 = new LinkedHashMap<>();
        alert1.put("id", "001");
        alert1.put("level", "warning");
        alert1.put("levelText", "警告");
        alert1.put("icon", "💧");
        alert1.put("iconBg", "#FFF8E1");
        alert1.put("title", "02 号园区 湿度过高");
        alert1.put("currentLabel", "当前数值");
        alert1.put("currentValue", "82%");
        alert1.put("thresholdLabel", "阈值上限");
        alert1.put("thresholdValue", "75%");
        alert1.put("time", "刚刚");
        list.add(alert1);

        // 告警卡片
        Map<String, Object> alert2 = new LinkedHashMap<>();
        alert2.put("id", "002");
        alert2.put("level", "alert");
        alert2.put("levelText", "警告");
        alert2.put("icon", "🌡️");
        alert2.put("iconBg", "#FFEBEA");
        alert2.put("title", "03 号园区 温度过高");
        alert2.put("currentLabel", "实时数值");
        alert2.put("currentValue", "32.4℃");
        alert2.put("thresholdLabel", "告警阈值");
        alert2.put("thresholdValue", "28.0℃");
        alert2.put("time", "刚刚");
        list.add(alert2);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totalCount", 2);
        data.put("criticalCount", 2);
        data.put("warningCount", 3);
        data.put("list", list);
        return Result.success(data);
    }

    /**
     * 获取告警统计数据
     */
    @GetMapping("/stats/{deviceId}")
    public Result getStats(@PathVariable String deviceId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totalCount", 2);
        data.put("criticalCount", 2);
        data.put("warningCount", 3);
        return Result.success(data);
    }

    /**
     * 处理告警
     */
    @PostMapping("/handle")
    public Result handleAlarm(@RequestBody Map<String, String> params) {
        String alarmId = params.get("alarmId");
        return Result.success(Map.of("success", true, "message", "处理成功"));
    }
}
