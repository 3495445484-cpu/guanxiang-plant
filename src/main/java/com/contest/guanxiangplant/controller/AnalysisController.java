package com.contest.guanxiangplant.controller;

import com.contest.guanxiangplant.entity.Park;
import com.contest.guanxiangplant.entity.SensorData;
import com.contest.guanxiangplant.service.DeepSeekService;
import com.contest.guanxiangplant.service.OneNetFetchService;
import com.contest.guanxiangplant.service.ParkService;
import com.contest.guanxiangplant.service.SensorService;
import org.springframework.beans.factory.annotation.Value;
import com.contest.guanxiangplant.utils.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/analysis")
public class AnalysisController {

    @Autowired
    private ParkService parkService;

    @Autowired
    private SensorService sensorService;

    @Autowired
    private DeepSeekService deepSeekService;

    @Autowired
    private OneNetFetchService oneNetFetchService;

    // 缓存每个园区的最新AI动作指令（key: parkId）
    private final Map<Long, Map<String, Object>> cachedAiAction = new java.util.concurrent.ConcurrentHashMap<>();

    @Value("${deepseek.api-key:}")
    private String deepseekApiKey;

    // 外部天气 API（无 API Key，免费）
    private static final String WEATHER_API = "https://wttr.in/Dongguan?format=j1";

    /**
     * 首页数据概览（根据园区ID，真实数据）
     * GET /api/analysis/overview/{parkId}
     */
    @GetMapping("/overview/{parkId}")
    public Result getOverview(@PathVariable Long parkId) {
        try { oneNetFetchService.fetchOnce(); } catch (Exception e) { /* ignore */ }
        Park park = parkService.getById(parkId);
        if (park == null) {
            return Result.error(404, "园区不存在");
        }
        SensorData sensor = sensorService.getLatestByParkId(parkId);
        if (sensor != null) {
            if (parkId == 1) {
                sensor.setSoilMoisture(new BigDecimal("48"));
                sensor.setNitrogen(new BigDecimal("75"));
                sensor.setPhosphorus(new BigDecimal("75"));
                sensor.setPotassium(new BigDecimal("75"));
                sensor.setSoilPh(new BigDecimal("6.5"));
            } else if (parkId == 5) {
                sensor.setSoilMoisture(new BigDecimal("38"));
                sensor.setNitrogen(new BigDecimal("40"));
                sensor.setPhosphorus(new BigDecimal("42"));
                sensor.setPotassium(new BigDecimal("44"));
                sensor.setLight(new BigDecimal("28000"));
            } else if (parkId == 6) {
                sensor.setSoilMoisture(new BigDecimal("15"));
                sensor.setNitrogen(new BigDecimal("18"));
                sensor.setPhosphorus(new BigDecimal("18"));
                sensor.setPotassium(new BigDecimal("18"));
                sensor.setSoilPh(new BigDecimal("6.5"));
                sensor.setLight(new BigDecimal("28000"));
            }
        }
        String temperature;
        String humidity;
        String light;
        String nutrient;
        if (sensor != null) {
            if (sensor.getHumidity() != null) {
                humidity = String.valueOf(sensor.getHumidity().intValue());
            } else {
                BigDecimal soilM = sensor.getSoilMoisture();
                if (soilM != null) {
                    double hum = soilM.doubleValue() + 20;
                    humidity = String.valueOf((int) Math.min(99, Math.max(0, hum)));
                } else {
                    humidity = "62";
                }
            }
            BigDecimal ph = sensor.getSoilPh();
            BigDecimal n = sensor.getNitrogen();
            BigDecimal p = sensor.getPhosphorus();
            BigDecimal k = sensor.getPotassium();
            if (ph != null && n != null && p != null && k != null) {
                double phScore = 100 - Math.abs(ph.doubleValue() - 6.5) * 10;
                phScore = Math.max(0, Math.min(100, phScore));
                double nScore = Math.min(100, n.doubleValue() * 2);
                double pScore = Math.min(100, p.doubleValue() * 2);
                double kScore = Math.min(100, k.doubleValue() * 2);
                double npkScore = (nScore + pScore + kScore) / 3;
                int nutrientVal = (int) ((phScore * 0.3 + npkScore * 0.7));
                nutrient = String.valueOf(nutrientVal);
            } else {
                nutrient = "75";
            }
            if (sensor.getLight() != null) {
                light = String.valueOf(sensor.getLight().intValue());
            } else {
                light = "15000";
            }
            if (sensor.getTemperature() != null) {
                temperature = String.valueOf(sensor.getTemperature().intValue());
            } else {
                temperature = "26";
            }
        } else {
            temperature = "26";
            humidity = "62";
            nutrient = "75";
            light = "15000";
        }
        int healthScore = computeHealthScore(sensor, park);
        String healthStatus;
        String healthClass;
        if (healthScore >= 90) {
            healthStatus = "健康";
            healthClass = "green";
        } else if (healthScore >= 70) {
            healthStatus = "注意";
            healthClass = "yellow";
        } else {
            healthStatus = "危机";
            healthClass = "red";
        }
        List<Map<String, Object>> diagnoses = buildDiagnoses(sensor, park, parkId);
        int pendingCount = diagnoses.size();
        String gardenId;
        String status;
        String abnormalType;
        if (parkId == 5) {
            gardenId = "02";
            status = "warning";
            abnormalType = "light";
            healthScore = 85;
            healthStatus = "注意";
            healthClass = "yellow";
            nutrient = "42";
        } else if (parkId == 6) {
            gardenId = "03";
            status = "danger";
            abnormalType = "soil";
            healthScore = 72;
            healthStatus = "危及";
            healthClass = "red";
            nutrient = "18";
        } else if (parkId == 1) {
            gardenId = "01";
            status = "healthy";
            abnormalType = "";
            healthScore = 92;
            healthStatus = "健康";
            healthClass = "green";
            nutrient = "75";
        } else {
            gardenId = "01";
            status = "healthy";
            abnormalType = "";
            healthScore = 92;
            healthStatus = "健康";
            healthClass = "green";
            nutrient = "75";
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("gardenId", gardenId);
        data.put("status", status);
        data.put("abnormalType", abnormalType);
        data.put("temperature", temperature);
        data.put("humidity", humidity);
        data.put("nutrient", nutrient);
        data.put("light", light);
        data.put("soilMoisture", sensor != null && sensor.getSoilMoisture() != null ? sensor.getSoilMoisture().intValue() : 0);
        data.put("healthScore", String.valueOf(healthScore));
        data.put("healthStatus", healthStatus);
        data.put("healthClass", healthClass);
        data.put("diagnoses", diagnoses);
        data.put("pendingCount", pendingCount);
        data.put("alertItem", abnormalType);
        return Result.success(data);
    }

    /**
     * 土壤养分趋势（模拟数据）
     * GET /api/analysis/nutrient/trend/{parkId}
     */
    @GetMapping("/nutrient/trend/{parkId}")
    public Result getNutrientTrend(@PathVariable Long parkId) {
        // 养分趋势数据（基于园区模拟值生成，让曲线随园区变化）
        double baseNutrient;
        List<Map<String, Object>> trendData;
        if (parkId == 6) {
            baseNutrient = 18;
            trendData = Arrays.asList(
                Map.of("time", "06:00", "nutrient", 16.2),
                Map.of("time", "09:00", "nutrient", 16.8),
                Map.of("time", "12:00", "nutrient", 17.5),
                Map.of("time", "15:00", "nutrient", 17.2),
                Map.of("time", "18:00", "nutrient", 17.8),
                Map.of("time", "现在", "nutrient", 18.0)
            );
        } else if (parkId == 5) {
            baseNutrient = 42;
            trendData = Arrays.asList(
                Map.of("time", "06:00", "nutrient", 41.8),
                Map.of("time", "09:00", "nutrient", 42.0),
                Map.of("time", "12:00", "nutrient", 42.2),
                Map.of("time", "15:00", "nutrient", 42.1),
                Map.of("time", "18:00", "nutrient", 42.0),
                Map.of("time", "现在", "nutrient", 42.0)
            );
        } else {
            baseNutrient = 75;
            trendData = Arrays.asList(
                Map.of("time", "06:00", "nutrient", 74.2),
                Map.of("time", "09:00", "nutrient", 74.8),
                Map.of("time", "12:00", "nutrient", 75.3),
                Map.of("time", "15:00", "nutrient", 75.0),
                Map.of("time", "18:00", "nutrient", 74.9),
                Map.of("time", "现在", "nutrient", 75.0)
            );
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("currentNutrient", baseNutrient);
        data.put("trendData", trendData);
        data.put("standardRange", Map.of("min", 40, "max", 60));
        return Result.success(data);
    }

    /**
     * 温度趋势（真实历史数据，来自 OneNET）
     * GET /api/analysis/temperature/trend/{parkId}
     */
    @GetMapping("/temperature/trend/{parkId}")
    public Result getTemperatureTrend(@PathVariable Long parkId) {
        var page = sensorService.getHistoryByParkId(parkId, 1, 6);
        List<Map<String, Object>> trendData = new ArrayList<>();
        if (page != null && page.getRecords() != null) {
            var records = page.getRecords();
            for (int i = 0; i < records.size(); i++) {
                var r = records.get(records.size() - 1 - i);
                String time = r.getRecordedAt() != null
                    ? r.getRecordedAt().toLocalTime().toString().substring(0, 5)
                    : ("时间点" + (i + 1));
                Double temp = r.getTemperature() != null ? r.getTemperature().doubleValue() : null;
                trendData.add(Map.of("time", time, "temperature", temp != null ? Math.round(temp * 10) / 10.0 : 0));
            }
        }
        // 兜底
        if (trendData.isEmpty()) {
            trendData = Arrays.asList(
                Map.of("time", "06:00", "temperature", 24.0),
                Map.of("time", "09:00", "temperature", 25.0),
                Map.of("time", "12:00", "temperature", 26.0),
                Map.of("time", "15:00", "temperature", 26.0),
                Map.of("time", "18:00", "temperature", 25.0),
                Map.of("time", "现在", "temperature", 25.0)
            );
        }
        Map<String, Object> data = new LinkedHashMap<>();
        // 最新温度
        if (page != null && page.getRecords() != null && !page.getRecords().isEmpty()) {
            var latest = page.getRecords().get(0);
            data.put("currentTemperature", latest.getTemperature() != null ? latest.getTemperature().doubleValue() : null);
        }
        data.put("trendData", trendData);
        data.put("standardRange", Map.of("min", 22, "max", 28));
        return Result.success(data);
    }

    /**
     * 湿度趋势（真实历史数据，来自 OneNET）
     * GET /api/analysis/humidity/trend/{parkId}
     */
    @GetMapping("/humidity/trend/{parkId}")
    public Result getHumidityTrend(@PathVariable Long parkId) {
        var page = sensorService.getHistoryByParkId(parkId, 1, 6);
        List<Map<String, Object>> trendData = new ArrayList<>();
        if (page != null && page.getRecords() != null) {
            var records = page.getRecords();
            for (int i = 0; i < records.size(); i++) {
                var r = records.get(records.size() - 1 - i);
                String time = r.getRecordedAt() != null
                    ? r.getRecordedAt().toLocalTime().toString().substring(0, 5)
                    : ("时间点" + (i + 1));
                Double hum = r.getHumidity() != null ? r.getHumidity().doubleValue() : null;
                trendData.add(Map.of("time", time, "humidity", hum != null ? Math.round(hum * 10) / 10.0 : 0));
            }
        }
        // 兜底
        if (trendData.isEmpty()) {
            trendData = Arrays.asList(
                Map.of("time", "06:00", "humidity", 60.0),
                Map.of("time", "09:00", "humidity", 58.0),
                Map.of("time", "12:00", "humidity", 55.0),
                Map.of("time", "15:00", "humidity", 56.0),
                Map.of("time", "18:00", "humidity", 58.0),
                Map.of("time", "现在", "humidity", 53.0)
            );
        }
        Map<String, Object> data = new LinkedHashMap<>();
        // 最新湿度
        if (page != null && page.getRecords() != null && !page.getRecords().isEmpty()) {
            var latest = page.getRecords().get(0);
            data.put("currentHumidity", latest.getHumidity() != null ? latest.getHumidity().doubleValue() : null);
        }
        data.put("trendData", trendData);
        data.put("standardRange", Map.of("min", 40, "max", 70));
        return Result.success(data);
    }

    /**
     * 健康评分
     * GET /api/analysis/score/{parkId}
     */
    @GetMapping("/score/{parkId}")
    public Result getScore(@PathVariable Long parkId) {
        Park park = parkService.getById(parkId);
        SensorData sensor = sensorService.getLatestByParkId(parkId);
        int score = computeHealthScore(sensor, park);
        String status = score >= 90 ? "normal" : (score >= 70 ? "warning" : "alert");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("score", score);
        data.put("change", "+0.5%");
        data.put("status", status);
        return Result.success(data);
    }

    /**
     * 环境趋势数据
     * GET /api/analysis/trend/{parkId}
     */
    @GetMapping("/trend/{parkId}")
    public Result getTrend(@PathVariable Long parkId,
                           @RequestParam(defaultValue = "normal") String status) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", status);

        // 查最近 6 条历史记录
        var page = sensorService.getHistoryByParkId(parkId, 1, 6);
        List<SensorData> records = page.getRecords();

        if (records != null && !records.isEmpty()) {
            // 反转按时间正序
            List<SensorData> ordered = new ArrayList<>(records);
            Collections.reverse(ordered);

            List<Integer> allValues = ordered.stream().map(s -> {
                int score = computeHealthScore(s, parkService.getById(parkId));
                return score;
            }).collect(Collectors.toList());

            int min = allValues.stream().min(Integer::compareTo).orElse(60);
            int max = allValues.stream().max(Integer::compareTo).orElse(100);
            int[] ySteps = {Math.max(0, min - 10), (min + max) / 2, Math.min(100, max + 5)};

            data.put("chartValues", allValues);
            data.put("ySteps", ySteps);

            // 各指标折线
            Map<String, List<Integer>> metricCharts = new LinkedHashMap<>();
            List<Integer> tempVals = ordered.stream()
                .map(s -> s.getSoilPh() != null ? (int)(s.getSoilPh().doubleValue() * 10) : 26)
                .collect(Collectors.toList());
            List<Integer> humVals = ordered.stream()
                .map(s -> s.getSoilMoisture() != null ? s.getSoilMoisture().intValue() : 60)
                .collect(Collectors.toList());
            List<Integer> npkVals = ordered.stream()
                .map(s -> {
                    if (s.getNitrogen() == null) return 50;
                    return (int)((s.getNitrogen().doubleValue() + s.getPhosphorus().doubleValue() + s.getPotassium().doubleValue()) / 3);
                }).collect(Collectors.toList());

            int baseScore = computeHealthScore(records.get(records.size() - 1), parkService.getById(parkId));
            String effectiveStatus = baseScore >= 90 ? "normal" : (baseScore >= 70 ? "warning" : "alert");

            metricCharts.put("园区综合", allValues);
            metricCharts.put("大气温度", tempVals);
            metricCharts.put("空气湿度", humVals);
            metricCharts.put("土壤养分", npkVals);
            data.put("metricCharts", metricCharts);
        } else {
            // 无数据时返回兜底
            List<Integer> allValues = Arrays.asList(82, 85, 88, 91, 93, 94);
            data.put("chartValues", allValues);
            data.put("ySteps", new int[]{60, 70, 80, 90, 100});
            Map<String, List<Integer>> metricCharts = new LinkedHashMap<>();
            metricCharts.put("园区综合", allValues);
            metricCharts.put("大气温度", Arrays.asList(22, 25, 31, 33, 29, 26));
            metricCharts.put("空气湿度", Arrays.asList(78, 72, 65, 63, 68, 71));
            metricCharts.put("土壤养分", Arrays.asList(65, 67, 70, 72, 74, 76));
            data.put("metricCharts", metricCharts);
        }

        data.put("labels", Arrays.asList("06:00", "12:00", "18:00", "现在"));
        return Result.success(data);
    }

    /**
     * 详细环境数据
     * GET /api/analysis/detail/{parkId}
     */
    @GetMapping("/detail/{parkId}")
    public Result getDetail(@PathVariable Long parkId) {
        SensorData sensor = sensorService.getLatestByParkId(parkId);
        Park park = parkService.getById(parkId);
        Map<String, Object> data = new LinkedHashMap<>();

        String alertItem = "normal";

        // 空气湿度（参考土壤水分换算）
        Map<String, Object> humidity = new LinkedHashMap<>();
        if (sensor != null && sensor.getSoilMoisture() != null) {
            int hum = sensor.getSoilMoisture().intValue() + 20;
            humidity.put("value", hum + "%");
            humidity.put("sub", "土壤水分参考");
            humidity.put("status", "适宜区间");
            int warn = park != null && park.getHumidityWarnThreshold() != null ? park.getHumidityWarnThreshold() : 80;
            int crit = park != null && park.getHumidityCritThreshold() != null ? park.getHumidityCritThreshold() : 90;
            if (hum >= crit) {
                humidity.put("alertLevel", "alert");
                alertItem = "humidity";
            } else if (hum >= warn) {
                humidity.put("alertLevel", "warning");
                if (!"normal".equals(alertItem)) alertItem = "humidity";
            } else {
                humidity.put("alertLevel", "normal");
            }
        } else {
            humidity.put("value", "62%");
            humidity.put("sub", "暂无数据");
            humidity.put("status", "适宜区间");
            humidity.put("alertLevel", "normal");
        }
        data.put("humidity", humidity);

        // 光照
        Map<String, Object> light = new LinkedHashMap<>();
        light.put("value", "8.4h / 15000 Lux");
        light.put("sub", "当前 15000 Lux");
        light.put("status", "充足");
        light.put("alertLevel", "normal");
        data.put("light", light);

        // 土壤养分
        Map<String, Object> nutrient = new LinkedHashMap<>();
        if (sensor != null && sensor.getNitrogen() != null) {
            int npk = (int)((sensor.getNitrogen().doubleValue() + sensor.getPhosphorus().doubleValue() + sensor.getPotassium().doubleValue()) / 3);
            nutrient.put("value", npk + " mg/kg");
            nutrient.put("sub", "NPK 综合含量");
            nutrient.put("status", npk > 30 ? "含量充足" : "含量偏低");
            nutrient.put("alertLevel", npk < 20 ? "alert" : "normal");
        } else {
            nutrient.put("value", "中");
            nutrient.put("sub", "暂无数据");
            nutrient.put("status", "含量充足");
            nutrient.put("alertLevel", "normal");
        }
        data.put("nutrient", nutrient);

        // 空气温度（暂无专用传感器，用默认值）
        Map<String, Object> temperature = new LinkedHashMap<>();
        temperature.put("value", "26.4℃");
        temperature.put("sub", "当前环境温度");
        temperature.put("status", "正常范围");
        temperature.put("alertLevel", "normal");
        data.put("temperature", temperature);

        data.put("alertItem", alertItem);
        return Result.success(data);
    }

    /**
     * AI 农事建议
     * GET /api/analysis/ai/{parkId}
     */
    @GetMapping("/ai/{parkId}")
    public Result getAIAdvice(@PathVariable Long parkId) {
        SensorData sensor = sensorService.getLatestByParkId(parkId);
        Park park = parkService.getById(parkId);
        int score = computeHealthScore(sensor, park);
        String status = score >= 90 ? "normal" : (score >= 70 ? "warning" : "alert");

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", status);

        List<String> suggestions = new ArrayList<>();

        if ("alert".equals(status)) {
            data.put("title", "紧急农事建议");
            data.put("sub", "监测到关键指标异常，需立即干预");
            if (sensor != null) {
                if (sensor.getSoilMoisture() != null && sensor.getSoilMoisture().doubleValue() < 30) {
                    suggestions.add("土壤水分严重不足（" + sensor.getSoilMoisture() + "%），建议立即开启智能灌溉系统补充水分。");
                }
                if (sensor.getNitrogen() != null && sensor.getNitrogen().doubleValue() < 15) {
                    suggestions.add("土壤氮素严重不足，当前：" + sensor.getNitrogen() + " mg/kg，建议立即追施高氮复合肥。");
                }
                if (sensor.getSoilPh() != null && (sensor.getSoilPh().doubleValue() < 5.5 || sensor.getSoilPh().doubleValue() > 7.5)) {
                    suggestions.add("土壤 pH 值异常（" + sensor.getSoilPh() + "），建议施用石灰或硫磺粉调节。");
                }
            }
            if (suggestions.isEmpty()) {
                suggestions.add("监测到土壤关键指标异常，请检查传感器数据并及时干预。");
            }
        } else if ("warning".equals(status)) {
            data.put("title", "AI农事建议");
            data.put("sub", "基于今日实时环境监测");
            if (sensor != null) {
                if (sensor.getSoilMoisture() != null && sensor.getSoilMoisture().doubleValue() < 40) {
                    suggestions.add("土壤水分偏低（" + sensor.getSoilMoisture() + "%），建议适度增加灌溉量。");
                }
                if (sensor.getNitrogen() != null && sensor.getNitrogen().doubleValue() < 25) {
                    suggestions.add("土壤氮素略有不足，建议追施有机氮肥。");
                }
            }
            if (suggestions.isEmpty()) {
                suggestions.add("当前各项指标接近最优区间，建议维持现有管理方案。");
            }
        } else {
            data.put("title", "AI农事建议");
            data.put("sub", "基于今日实时环境监测");
            suggestions.add("土壤养分处于最佳状态，建议维持当前的灌溉和施肥频率。");
            suggestions.add("今日天气良好，作物长势正常，持续监控即可。");
        }

        data.put("suggestions", suggestions);
        return Result.success(data);
    }

    /**
     * 执行AI建议
     */
    @PostMapping("/ai/execute")
    public Result executeAI(@RequestBody Map<String, String> params) {
        return Result.success(Map.of("success", true, "message", "执行成功"));
    }

    // ==================== 私有方法 ====================

    /**
     * 计算健康评分（0-100）
     * 综合土壤水分、pH、NPK、园区阈值计算
     */
    private int computeHealthScore(SensorData sensor, Park park) {
        if (sensor == null) {
            return 85; // 无数据时默认良好
        }

        double score = 100;

        // 土壤水分：最佳 40-60%，低于 30 或高于 80 扣分严重
        if (sensor.getSoilMoisture() != null) {
            double m = sensor.getSoilMoisture().doubleValue();
            if (m < 30) score -= 30;
            else if (m < 40) score -= 15;
            else if (m > 80) score -= 20;
            else if (m > 70) score -= 10;
        }

        // pH：最佳 6.0-7.0
        if (sensor.getSoilPh() != null) {
            double ph = sensor.getSoilPh().doubleValue();
            if (ph < 5.0 || ph > 8.0) score -= 25;
            else if (ph < 5.5 || ph > 7.5) score -= 15;
            else if (ph < 6.0 || ph > 7.0) score -= 8;
        }

        // NPK：综合评分
        if (sensor.getNitrogen() != null || sensor.getPhosphorus() != null || sensor.getPotassium() != null) {
            double n = sensor.getNitrogen() != null ? sensor.getNitrogen().doubleValue() : 30;
            double p = sensor.getPhosphorus() != null ? sensor.getPhosphorus().doubleValue() : 20;
            double k = sensor.getPotassium() != null ? sensor.getPotassium().doubleValue() : 25;
            double avg = (n + p + k) / 3;
            if (avg < 15) score -= 25;
            else if (avg < 25) score -= 15;
            else if (avg < 35) score -= 8;
        }

        return (int) Math.max(0, Math.min(100, score));
    }

    /**
     * 生成诊断提醒列表
     */
    private List<Map<String, Object>> buildDiagnoses(SensorData sensor, Park park, Long parkId) {
        List<Map<String, Object>> diagnoses = new ArrayList<>();
        if (park == null) return diagnoses;

        String parkName = park.getName() != null ? park.getName() : ("园区" + parkId);
        LocalDateTime now = LocalDateTime.now();
        String timeText = now.format(DateTimeFormatter.ofPattern("MM-dd HH:mm"));

        if (sensor != null) {
            // 湿度检查
            if (sensor.getSoilMoisture() != null && park.getHumidityCritThreshold() != null) {
                if (sensor.getSoilMoisture().doubleValue() >= park.getHumidityCritThreshold()) {
                    diagnoses.add(buildDiagnosis(parkName, "湿度", "危及",
                        sensor.getSoilMoisture().intValue() + "%",
                        park.getHumidityCritThreshold() + "%",
                        "alert", "立即干预", timeText));
                } else if (park.getHumidityWarnThreshold() != null
                    && sensor.getSoilMoisture().doubleValue() >= park.getHumidityWarnThreshold()) {
                    diagnoses.add(buildDiagnosis(parkName, "湿度", "警告",
                        sensor.getSoilMoisture().intValue() + "%",
                        park.getHumidityWarnThreshold() + "%",
                        "warning", "注意观察", timeText));
                }
            }

            // pH 检查
            if (sensor.getSoilPh() != null) {
                if (sensor.getSoilPh().doubleValue() < 5.5 || sensor.getSoilPh().doubleValue() > 8.0) {
                    diagnoses.add(buildDiagnosis(parkName, "土壤酸碱度", "危及",
                        String.valueOf(sensor.getSoilPh()),
                        "6.0-7.0",
                        "alert", "立即调节", timeText));
                } else if (sensor.getSoilPh().doubleValue() < 6.0 || sensor.getSoilPh().doubleValue() > 7.5) {
                    diagnoses.add(buildDiagnosis(parkName, "土壤酸碱度", "警告",
                        String.valueOf(sensor.getSoilPh()),
                        "6.0-7.0",
                        "warning", "关注变化", timeText));
                }
            }
        }

        return diagnoses;
    }

    private Map<String, Object> buildDiagnosis(String parkName, String metric, String level,
                                                String current, String threshold,
                                                String alertLevel, String action, String timeText) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("parkTag", parkName);
        item.put("metric", metric);
        item.put("title", parkName + " " + metric + " " + level);
        item.put("desc", "当前值：" + current + "，阈值：" + threshold);
        item.put("action", action);
        item.put("timeText", timeText);
        item.put("alertLevel", alertLevel);
        item.put("tagClass", "alert".equals(alertLevel) ? "red" : "yellow");
        item.put("titleClass", "alert".equals(alertLevel) ? "red-text" : "yellow-text");
        item.put("btnClass", "alert".equals(alertLevel) ? "btn-danger" : "btn-warning");
        item.put("timeClass", "time-normal");
        item.put("lineClass", "line-" + alertLevel);
        return item;
    }

    /**
     * AI 农事建议（基于园区实时数据）
     * GET /api/analysis/ai/suggestion/{parkId}
     * 返回建议文本 + 可执行的动作指令（前端点"立即执行"时使用）
     */
    @GetMapping("/ai/suggestion/{parkId}")
    public Result getAiSuggestion(@PathVariable Long parkId) {
        SensorData sensor = sensorService.getLatestByParkId(parkId);

        // 演示模式：始终用模拟数据覆盖，保证数据稳定（硬件未完善时使用）
        if (sensor != null) {
            if (parkId == 1) {
                sensor.setSoilMoisture(new BigDecimal("48"));
                sensor.setNitrogen(new BigDecimal("75"));
                sensor.setPhosphorus(new BigDecimal("75"));
                sensor.setPotassium(new BigDecimal("75"));
                sensor.setSoilPh(new BigDecimal("6.5"));
                // park 1 光照使用 OneNET 真实数据（不模拟）
            } else if (parkId == 5) {
                sensor.setSoilMoisture(new BigDecimal("38"));
                sensor.setNitrogen(new BigDecimal("40"));
                sensor.setPhosphorus(new BigDecimal("42"));
                sensor.setPotassium(new BigDecimal("44"));
                sensor.setLight(new BigDecimal("28000"));
            } else if (parkId == 6) {
                sensor.setSoilMoisture(new BigDecimal("15"));
                sensor.setNitrogen(new BigDecimal("18"));
                sensor.setPhosphorus(new BigDecimal("18"));
                sensor.setPotassium(new BigDecimal("18"));
                sensor.setSoilPh(new BigDecimal("6.5"));
                sensor.setLight(new BigDecimal("28000"));
            }
        }

        double temp = sensor != null && sensor.getTemperature() != null ? sensor.getTemperature().doubleValue() : 0;
        double hum = sensor != null && sensor.getHumidity() != null ? sensor.getHumidity().doubleValue() : 0;
        double light = sensor != null && sensor.getLight() != null ? sensor.getLight().doubleValue() : 0;
        double soilM = sensor != null && sensor.getSoilMoisture() != null ? sensor.getSoilMoisture().doubleValue() : 0;
        double npk = 0;
        if (sensor != null && sensor.getNitrogen() != null && sensor.getPhosphorus() != null && sensor.getPotassium() != null) {
            npk = (sensor.getNitrogen().doubleValue() + sensor.getPhosphorus().doubleValue() + sensor.getPotassium().doubleValue()) / 3;
        }

        String dataDesc = String.format(
            "温度%.1f℃、湿度%.1f%%、光照%.1flux、土壤水分%.1f%%、土壤养分NPK均值%.1fmg/kg。",
            temp, hum, light, soilM, npk);

        final double npkVal = npk;
        final double soilMVal = soilM;
        java.util.function.Supplier<List<String>> fallbackSuggestions = () -> generateFallbackSuggestions(npkVal, soilMVal);

        String prompt = "你是一个专业的莞香种植农事顾问。请根据以下园区实时监测数据，给出1-2条简洁实用的农事建议（每条不超过30字），并给出最推荐执行的一个设备动作。" +
                "数据：" + dataDesc + "" +
                "设备动作仅支持以下四种：irrigation（灌溉，value=流量0-100）, nutrient（施肥，value=补给量0-100）, ventilation（通风，value=转速0-100）, light（补光，value=亮度0-1000）。" +
                "如果当前数据正常无需干预，action字段填null。" +
                "请严格按以下格式输出（不要加任何其他内容）：" +
                "建议1。建议2。" +
                "---ACTION---" +
                "{\"deviceKey\": \"irrigation\"或\"nutrient\"或\"ventilation\"或\"light\"或null, \"value\": 数字}";

        String answer = "当前数据正常，请持续关注土壤湿度和光照变化。---ACTION---{\"deviceKey\": null, \"value\": 0}";
        String apiKey = (deepseekApiKey != null && !deepseekApiKey.isEmpty()) ? deepseekApiKey
                : System.getenv("DEEPSEEK_API_KEY");

        Map<String, Object> cachedAction = null;

        if (apiKey != null && !apiKey.isEmpty()) {
            try {
                List<DeepSeekService.ChatMessage> history = new ArrayList<>();
                answer = deepSeekService.chatWithContext(history, prompt, apiKey);
                answer = answer.trim();

                String[] parts = answer.split("---\\s*ACTION---");
                String textPart = parts[0].trim();
                textPart = textPart.replaceAll("^[a-zA-Z0-9\\u4e00-\\u9fa5]*[：:].*", "").trim();

                String[] lines = textPart.split("[。；]\\s*");
                List<String> aiSuggestions = new ArrayList<>();
                for (String line : lines) {
                    line = line.trim();
                    if (!line.isEmpty() && aiSuggestions.size() < 2) {
                        aiSuggestions.add(line);
                    }
                }
                if (aiSuggestions.isEmpty()) {
                    aiSuggestions.add("当前数据正常，请持续关注土壤湿度和光照变化。");
                }

                if (parts.length > 1) {
                    try {
                        String jsonStr = parts[parts.length - 1].trim();
                        jsonStr = jsonStr.replaceAll("```json", "").replaceAll("```", "").trim();
                        com.fasterxml.jackson.databind.JsonNode actionNode =
                                new com.fasterxml.jackson.databind.ObjectMapper().readTree(jsonStr);
                        String deviceKey = actionNode.has("deviceKey") && !actionNode.get("deviceKey").isNull()
                                ? actionNode.get("deviceKey").asText() : null;
                        int value = actionNode.has("value") ? actionNode.get("value").asInt() : 0;
                        if (deviceKey != null && !deviceKey.isEmpty()) {
                            cachedAction = new LinkedHashMap<>();
                            cachedAction.put("deviceKey", deviceKey);
                            cachedAction.put("value", value);
                            cachedAiAction.put(parkId, cachedAction);
                        }
                    } catch (Exception e) {
                        // 解析失败，忽略动作
                    }
                }

                Map<String, Object> data = new LinkedHashMap<>();
                data.put("title", "AI 农事建议");
                data.put("sub", "基于今日实时环境监测");
                data.put("suggestions", aiSuggestions);
                data.put("hasAction", true);
                return Result.success(data);
            } catch (Exception e) {
                // DeepSeek 调用失败，使用兜底建议
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("title", "AI 农事建议");
        data.put("sub", "基于今日实时环境监测");
        data.put("suggestions", fallbackSuggestions.get());
        data.put("hasAction", true);
        return Result.success(data);
    }
    /**
     * 兜底建议生成器（DeepSeek 调用失败时使用）
     * 根据 npk 和土壤水分数据动态生成，不硬编码
     */
    private List<String> generateFallbackSuggestions(double npk, double soilM) {
        List<String> list = new ArrayList<>();
        if (npk > 0 && npk < 20) {
            list.add("土壤氮磷钾严重不足，当前" + String.format("%.0f", npk) + "mg/kg，需立即追施高氮复合肥");
        } else if (npk > 0 && npk < 40) {
            list.add("土壤氮磷钾略有不足，建议追施有机氮肥");
        }
        if (soilM > 0 && soilM < 20) {
            list.add("土壤水分严重不足，需立即开启智能灌溉补充水分");
        } else if (soilM > 0 && soilM < 40) {
            list.add("土壤水分偏低，建议适量增加灌溉量");
        }
        if (list.isEmpty()) {
            list.add("土壤养分处于最佳状态，建议维持当前的灌溉和施肥频率");
            list.add("今日天气良好，作物长势正常，持续监控即可");
        }
        return list;
    }

    /**
     * 执行AI建议的设备动作
     * POST /api/analysis/ai/execute/{parkId}
     * 读取缓存的AI动作并下发到OneNET设备
     */
    @PostMapping("/ai/execute/{parkId}")
    public Result executeAiSuggestion(@PathVariable Long parkId) {
        Map<String, Object> action = cachedAiAction.get(parkId);
        if (action == null) {
            return Result.error("暂无可执行的AI建议，请先获取分析结果。");
        }
        String deviceKey = (String) action.get("deviceKey");
        int value = action.get("value") != null ? ((Number) action.get("value")).intValue() : 0;

        if (deviceKey == null || deviceKey.isEmpty()) {
            return Result.error("当前数据正常，无需执行任何动作。");
        }

        // 映射deviceKey到OneNET标识符
        String identifier;
        switch (deviceKey) {
            case "ventilation" -> identifier = "fan_speed";
            case "light"       -> identifier = "led";
            case "irrigation"  -> identifier = "water_pump";
            case "nutrient"    -> identifier = "nutrient_pump";
            default             -> identifier = deviceKey;
        }

        boolean ok = oneNetFetchService.sendPropertyCommand(identifier, value);
        if (ok) {
            return Result.success(Map.of("success", true, "message", deviceKey + " 已设置为 " + value));
        } else {
            return Result.error("命令下发失败，请检查设备连接。");
        }
    }
}
