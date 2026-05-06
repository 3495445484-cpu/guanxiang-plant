package com.contest.guanxiangplant.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.contest.guanxiangplant.entity.DeviceAutoConfig;
import com.contest.guanxiangplant.entity.SensorData;
import com.contest.guanxiangplant.mapper.DeviceAutoConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DeepSeek LLM 智能体
 * 自动分析传感器数据，自主决策并下发设备控制命令
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LLMAgentService {

    private final SensorService sensorService;
    private final OneNetFetchService oneNetFetchService;
    private final DeepSeekService deepSeekService;
    private final DeviceAutoConfigMapper deviceAutoConfigMapper;

    // 哪些园区开启了 LLM Agent（parkId -> true）
    private final Map<Long, Boolean> llmAgentEnabled = new ConcurrentHashMap<>();

    // 设备当前状态缓存（防抖）
    private final Map<String, Integer> deviceStateCache = new ConcurrentHashMap<>();

    // LLM Agent 是否在运行（避免重复触发）
    private final Map<Long, Boolean> runningFlags = new ConcurrentHashMap<>();

    // 每个园区的最优参数（LLM 分析后持续优化）
    // key: parkId, value: map of deviceKey -> optimal value
    private final Map<Long, Map<String, Integer>> optimalParams = new ConcurrentHashMap<>();

    @Value("${deepseek.api-key:}")
    private String deepseekApiKey;

    // ========== 对外接口 ==========

    private static final String LLM_AGENT_KEY = "__llm_agent__";

    /**
     * 开启园区的 LLM Agent（同时重置所有设备autoEnabled=true）
     */
    public void enable(Long parkId) {
        llmAgentEnabled.put(parkId, true);
        saveLlmmAgentDbFlag(parkId, true);
        log.info("[LLMAgent] parkId={} LLM智能体已开启", parkId);

        // 确保DB里有这5个设备的配置记录，且autoEnabled=true
        String[] llmKeys = {"fan_power", "led", "irrigation", "nutrient", "ventilation"};
        for (String key : llmKeys) {
            DeviceAutoConfig cfg = deviceAutoConfigMapper.selectOne(
                    new LambdaQueryWrapper<DeviceAutoConfig>()
                            .eq(DeviceAutoConfig::getParkId, parkId)
                            .eq(DeviceAutoConfig::getDeviceKey, key));
            if (cfg != null) {
                cfg.setAutoEnabled(true);
                cfg.setUpdateTime(java.time.LocalDateTime.now());
                deviceAutoConfigMapper.updateById(cfg);
            } else {
                cfg = new DeviceAutoConfig();
                cfg.setParkId(parkId);
                cfg.setDeviceKey(key);
                cfg.setAutoEnabled(true);
                cfg.setThreshold(-1.0);
                cfg.setCreateTime(java.time.LocalDateTime.now());
                cfg.setUpdateTime(java.time.LocalDateTime.now());
                deviceAutoConfigMapper.insert(cfg);
            }
        }

        // 立即执行一次
        executeAgent(parkId);
    }

    /**
     * 关闭园区的 LLM Agent
     */
    public void disable(Long parkId) {
        llmAgentEnabled.put(parkId, false);
        runningFlags.remove(parkId);
        saveLlmmAgentDbFlag(parkId, false);
        // 关闭时把数据库里的 autoEnabled 也清掉
        List<DeviceAutoConfig> configs = deviceAutoConfigMapper.selectList(
                new LambdaQueryWrapper<DeviceAutoConfig>().eq(DeviceAutoConfig::getParkId, parkId));
        for (DeviceAutoConfig cfg : configs) {
            cfg.setAutoEnabled(false);
            cfg.setUpdateTime(java.time.LocalDateTime.now());
            deviceAutoConfigMapper.updateById(cfg);
        }
        log.info("[LLMAgent] parkId={} LLM智能体已关闭", parkId);
    }

    /**
     * 持久化 LLM Agent 全局开关状态到数据库
     */
    private void saveLlmmAgentDbFlag(Long parkId, boolean enabled) {
        DeviceAutoConfig cfg = deviceAutoConfigMapper.selectOne(
                new LambdaQueryWrapper<DeviceAutoConfig>()
                        .eq(DeviceAutoConfig::getParkId, parkId)
                        .eq(DeviceAutoConfig::getDeviceKey, LLM_AGENT_KEY));
        if (cfg != null) {
            cfg.setAutoEnabled(enabled);
            cfg.setUpdateTime(java.time.LocalDateTime.now());
            deviceAutoConfigMapper.updateById(cfg);
        } else {
            cfg = new DeviceAutoConfig();
            cfg.setParkId(parkId);
            cfg.setDeviceKey(LLM_AGENT_KEY);
            cfg.setAutoEnabled(enabled);
            cfg.setCreateTime(java.time.LocalDateTime.now());
            cfg.setUpdateTime(java.time.LocalDateTime.now());
            deviceAutoConfigMapper.insert(cfg);
        }
    }

    /**
     * 查询园区 LLM Agent 状态
     */
    public boolean isEnabled(Long parkId) {
        // 优先查内存，内存没有则查数据库
        if (llmAgentEnabled.containsKey(parkId)) {
            return llmAgentEnabled.get(parkId);
        }
        // 服务器重启后内存丢失，从数据库恢复
        DeviceAutoConfig cfg = deviceAutoConfigMapper.selectOne(
                new LambdaQueryWrapper<DeviceAutoConfig>()
                        .eq(DeviceAutoConfig::getParkId, parkId)
                        .eq(DeviceAutoConfig::getDeviceKey, LLM_AGENT_KEY));
        boolean enabled = cfg != null && Boolean.TRUE.equals(cfg.getAutoEnabled());
        llmAgentEnabled.put(parkId, enabled);
        return enabled;
    }

    /**
     * 手动触发一次 LLM Agent 执行（供小程序开关调用）
     */
    public String triggerOnce(Long parkId) {
        if (!isEnabled(parkId)) {
            return "LLM智能体未开启，请先开启自动模式。";
        }
        return executeAgent(parkId);
    }

    /**
     * 定时驱动：每 60 秒巡检一次已开启 LLM Agent 的园区
     */
    @Scheduled(fixedRate = 60000)
    public void scheduledRun() {
        for (Long parkId : new ArrayList<>(llmAgentEnabled.keySet())) {
            if (Boolean.TRUE.equals(llmAgentEnabled.get(parkId))) {
                try {
                    executeAgent(parkId);
                } catch (Exception e) {
                    log.error("[LLMAgent] parkId={} 执行异常: {}", parkId, e.getMessage());
                }
            }
        }
    }

    // ========== 核心逻辑 ==========

    private String executeAgent(Long parkId) {
        // 防止并发重复执行
        if (Boolean.TRUE.equals(runningFlags.put(parkId, true))) {
            log.debug("[LLMAgent] parkId={} 正在执行中，跳过", parkId);
            return "执行中，请稍后...";
        }

        try {
            log.info("[LLMAgent] parkId={} 开始分析决策...", parkId);

            // 1. 获取最新传感器数据
            SensorData sensor = sensorService.getLatestByParkId(parkId);
            if (sensor == null) {
                return "暂无传感器数据，无法分析。";
            }

            double temp = getDouble(sensor.getTemperature());
            double hum = getDouble(sensor.getHumidity());
            double light = getDouble(sensor.getLight());
            double soilM = getDouble(sensor.getSoilMoisture());
            double nitrogen = getDouble(sensor.getNitrogen());
            double phosphorus = getDouble(sensor.getPhosphorus());
            double potassium = getDouble(sensor.getPotassium());
            double npk = (nitrogen + phosphorus + potassium) / 3;

            // 2. 读取当前最优参数（持续优化）
            Map<String, Integer> currentOptimal = optimalParams.computeIfAbsent(parkId, k -> new HashMap<>());
            int currentFanSpeed = currentOptimal.getOrDefault("fan_power", 50);
            int currentLedBrightness = currentOptimal.getOrDefault("led", 500);
            int currentWaterPump = currentOptimal.getOrDefault("water_pump", 50);
            int currentNutrientPump = currentOptimal.getOrDefault("nutrient_pump", 50);

            // 3. 构造 DeepSeek prompt（结构化输出）
            String prompt = buildPrompt(temp, hum, light, soilM, npk,
                    currentFanSpeed, currentLedBrightness, currentWaterPump, currentNutrientPump);

            // 4. 调用 DeepSeek
            String apiKey = (deepseekApiKey != null && !deepseekApiKey.isEmpty())
                    ? deepseekApiKey
                    : System.getenv("DEEPSEEK_API_KEY");
            if (apiKey == null || apiKey.isEmpty()) {
                return "DeepSeek API Key 未配置，请联系管理员。";
            }

            String response = deepSeekService.chatWithContext(new ArrayList<>(), prompt, apiKey);
            log.info("[LLMAgent] parkId={} DeepSeek响应: {}", parkId, response);

            // 5. 读取各设备的 autoEnabled 状态（只有开启托管的才控制）
            // DB的deviceKey映射到LLM设备标识
            Map<String, String> dbToLlmMap = Map.of(
                    "fan_power", "fan_power",
                    "led", "led",
                    "irrigation", "water_pump",
                    "nutrient", "nutrient_pump",
                    "ventilation", "fan_power"
            );
            Set<String> enabledDevices = new HashSet<>();
            enabledDevices.add("fan_power");
            enabledDevices.add("led");
            enabledDevices.add("water_pump");
            enabledDevices.add("nutrient_pump");
            List<DeviceAutoConfig> configs = deviceAutoConfigMapper.selectList(
                    new LambdaQueryWrapper<DeviceAutoConfig>().eq(DeviceAutoConfig::getParkId, parkId));
            for (DeviceAutoConfig cfg : configs) {
                String dbKey = cfg.getDeviceKey();
                String llmKey = dbToLlmMap.get(dbKey);
                if (llmKey != null) {
                    if (cfg.getAutoEnabled() != null && !cfg.getAutoEnabled()) {
                        enabledDevices.remove(llmKey);
                    } else {
                        enabledDevices.add(llmKey);
                    }
                }
            }
            log.info("[LLMAgent] parkId={} 本轮托管设备: {}", parkId, enabledDevices);

            // 6. 解析并执行动作
            String result = parseAndExecute(response, parkId, enabledDevices);

            // 6. 更新最优参数
            updateOptimalParams(parkId, response);

            log.info("[LLMAgent] parkId={} 执行完成: {}", parkId, result);
            return result;

        } finally {
            runningFlags.remove(parkId);
        }
    }

    private String buildPrompt(double temp, double hum, double light, double soilM, double npk,
                               int currentFanSpeed, int currentLedBrightness,
                               int currentWaterPump, int currentNutrientPump) {
        return """
            你是莞香种植园区的智能农业AI控制专家。你的职责是根据传感器实时数据，自主决策并输出设备控制指令。

            【当前传感器数据】
            - 空气温度：%.1f ℃
            - 空气湿度：%.1f %%
            - 光照强度：%.1f Lux
            - 土壤水分：%.1f %%
            - 土壤养分NPK均值：%.1f mg/kg

            【当前设备状态（当前设定值）】
            - 风扇转速：%d（范围0-100）
            - LED补光亮度：%d（范围0-255）
            - 水泵流量：%d（范围0-100）
            - 营养液泵：%d（范围0-100）

            【农事知识（参考）】
            - 莞香树最佳生长温度：22-30℃，高于32℃需加强通风，低于10℃需保温
            - 最佳光照：10000-20000 Lux，过强需遮阳
            - 最佳土壤水分：40-70%%
            - 最佳NPK：50 mg/kg以上

            【你的决策权】
            你需要根据以上数据，自主决定最优的设备控制参数，并严格按以下JSON格式输出（不要输出任何其他内容）：
            {
              "reasoning": "你的分析推理过程（20字以内）",
              "fan_power": 0-100的整数,
              "led": 0-255的整数,
              "water_pump": 0-100的整数,
              "nutrient_pump": 0-100的整数
            }
            如果某个设备当前状态已经很好不需要调整，仍然需要在对应字段写上你认为最优的值（可以保持不变）。
            """.formatted(temp, hum, light, soilM, npk,
                currentFanSpeed, currentLedBrightness, currentWaterPump, currentNutrientPump);
    }

    private String parseAndExecute(String response, Long parkId, Set<String> enabledDevices) {
        try {
            // 去掉可能有的 markdown 格式
            String jsonStr = response.trim();
            jsonStr = jsonStr.replaceAll("```json", "").replaceAll("```", "").trim();

            com.fasterxml.jackson.databind.JsonNode node =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(jsonStr);

            String reasoning = node.has("reasoning") ? node.get("reasoning").asText() : "分析完成";

            int fanPower = node.has("fan_power") ? node.get("fan_power").asInt() : -1;
            int led = node.has("led") ? node.get("led").asInt() : -1;
            int waterPump = node.has("water_pump") ? node.get("water_pump").asInt() : -1;
            int nutrientPump = node.has("nutrient_pump") ? node.get("nutrient_pump").asInt() : -1;

            List<String> actions = new ArrayList<>();

            // 下发并记录有效动作（只控制 autoEnabled=true 的设备）
            Integer cachedFan = deviceStateCache.get(parkId + "_fan_power");
            if (enabledDevices.contains("fan_power") && fanPower >= 0 && (cachedFan == null || fanPower != cachedFan)) {
                boolean ok = oneNetFetchService.sendPropertyCommand("fan_power", Math.min(fanPower, 100));
                if (ok) {
                    deviceStateCache.put(parkId + "_fan_power", fanPower);
                    actions.add("通风转速→" + fanPower);
                }
            }
            Integer cachedLed = deviceStateCache.get(parkId + "_led");
            if (enabledDevices.contains("led") && led >= 0 && (cachedLed == null || led != cachedLed)) {
                int ledVal = Math.min(Math.max(led, 0), 255);
                boolean ok = oneNetFetchService.sendPropertyCommand("led", ledVal);
                if (ok) {
                    deviceStateCache.put(parkId + "_led", led);
                    actions.add("亮度→" + led);
                }
            }
            Integer cachedWater = deviceStateCache.get(parkId + "_water_pump");
            if (enabledDevices.contains("water_pump") && waterPump >= 0 && (cachedWater == null || waterPump != cachedWater)) {
                boolean ok = oneNetFetchService.sendPropertyCommand("water_pump", waterPump);
                if (ok) {
                    deviceStateCache.put(parkId + "_water_pump", waterPump);
                    actions.add("灌溉→" + waterPump);
                }
            }
            Integer cachedNutrient = deviceStateCache.get(parkId + "_nutrient_pump");
            if (enabledDevices.contains("nutrient_pump") && nutrientPump >= 0 && (cachedNutrient == null || nutrientPump != cachedNutrient)) {
                boolean ok = oneNetFetchService.sendPropertyCommand("nutrient_pump", nutrientPump);
                if (ok) {
                    deviceStateCache.put(parkId + "_nutrient_pump", nutrientPump);
                    actions.add("施肥→" + nutrientPump);
                }
            }

            if (actions.isEmpty()) {
                return "数据正常，无需调整设备。";
            }
            return "已执行：" + String.join("、", actions);

        } catch (Exception e) {
            log.error("[LLMAgent] parkId={} 解析/执行失败: {}", parkId, e.getMessage());
            return "决策执行失败：" + e.getMessage();
        }
    }

    private void updateOptimalParams(Long parkId, String response) {
        try {
            String jsonStr = response.trim()
                    .replaceAll("```json", "").replaceAll("```", "").trim();
            com.fasterxml.jackson.databind.JsonNode node =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(jsonStr);

            Map<String, Integer> params = optimalParams.computeIfAbsent(parkId, k -> new HashMap<>());
            if (node.has("fan_power")) params.put("fan_power", node.get("fan_power").asInt());
            if (node.has("led")) params.put("led", node.get("led").asInt());
            if (node.has("water_pump")) params.put("water_pump", node.get("water_pump").asInt());
            if (node.has("nutrient_pump")) params.put("nutrient_pump", node.get("nutrient_pump").asInt());
        } catch (Exception e) {
            log.warn("[LLMAgent] 更新最优参数失败: {}", e.getMessage());
        }
    }

    private double getDouble(BigDecimal val) {
        return val != null ? val.doubleValue() : 0.0;
    }
}
