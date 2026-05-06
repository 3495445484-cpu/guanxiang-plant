package com.contest.guanxiangplant.controller;

import com.contest.guanxiangplant.entity.WeatherRecord;
import com.contest.guanxiangplant.service.WeatherService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/weather")
@RequiredArgsConstructor
public class WeatherController {

    private final WeatherService weatherService;

    /**
     * 手动触发一次天气记录
     * POST /api/weather/record
     */
    @PostMapping("/record")
    public Map<String, Object> record() {
        boolean ok = weatherService.recordWeather();
        Map<String, Object> result = new HashMap<>();
        result.put("code", ok ? 200 : 500);
        result.put("msg", ok ? "记录成功" : "记录失败");
        return result;
    }

    /**
     * 获取最新天气记录
     * GET /api/weather/latest
     */
    @GetMapping("/latest")
    public Map<String, Object> latest() {
        WeatherRecord r = weatherService.getLatest();
        Map<String, Object> result = new HashMap<>();
        if (r == null) {
            result.put("code", 404);
            result.put("msg", "暂无记录");
        } else {
            result.put("code", 200);
            result.put("data", r);
        }
        return result;
    }

    /**
     * 获取最近天气记录列表
     * GET /api/weather/history?limit=24
     */
    @GetMapping("/history")
    public Map<String, Object> history(@RequestParam(defaultValue = "24") int limit) {
        List<WeatherRecord> list = weatherService.getRecent(limit);
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("data", list);
        result.put("count", list.size());
        return result;
    }
}
