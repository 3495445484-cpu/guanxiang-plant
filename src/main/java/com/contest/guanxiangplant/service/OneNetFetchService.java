package com.contest.guanxiangplant.service;

import com.contest.guanxiangplant.entity.SensorData;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;

/**
 * OneNET 平台数据定时拉取服务
 * 定时从 OneNET 获取设备数据，存入本地数据库
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OneNetFetchService {

    private final SensorService sensorService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // ========== OneNET 配置（替换为你的实际值）==========
    private static final String PRODUCT_ID = "YPA151e4FY";
    private static final String ACCESS_KEY = "TyW502dfk03xx5enC5k5kx0xV0E77+EVA4mpQR95IY8=";
    private static final String DEVICE_NAME = "wendu";
    private static final String BASE_URL = "https://iot-api.heclouds.com";
    // =================================================

    // 园区ID列表（对应数据库：1=01号种植园集群, 5=02号科技种植区, 6=03号古树保护区）
    // 硬件设备只有一台，数据同时写入所有园区（展示用）
    private static final Long[] PARK_IDS = {1L, 5L, 6L};

    /**
     * 定时拉取：从 OneNET 获取设备最新属性数据并存储
     * 每分钟执行一次
     */
    @Scheduled(fixedRate = 60000) // 每 60 秒
    public void fetchAndSave() {
        log.info("[OneNetFetch] 开始拉取 OneNET 数据...");
        try {
            String auth = generateAuthorization();
            String url = BASE_URL + "/thingmodel/query-device-property?product_id="
                    + PRODUCT_ID + "&device_name=" + DEVICE_NAME;

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Authorization", auth)
                    .header("Accept", "application/json")
                    .GET()
                    .timeout(Duration.ofSeconds(15))
                    .build();

            HttpResponse<String> resp = client.send(request, HttpResponse.BodyHandlers.ofString());

            if (resp.statusCode() != 200) {
                log.error("[OneNetFetch] HTTP错误: {}", resp.statusCode());
                return;
            }

            log.info("[OneNetFetch] 原始响应: {}", resp.body());
            JsonNode root = objectMapper.readTree(resp.body());
            int code = root.has("code") ? root.get("code").asInt() : -1;
            if (code != 0) {
                log.error("[OneNetFetch] API错误: code={}, msg={}", code, root.has("msg") ? root.get("msg").asText() : "(无msg字段)");
                return;
            }

            // 解析数据（模板对象，用于提取温度/湿度/光照）
            SensorData sensorData = new SensorData();
            sensorData.setParkId(PARK_IDS[0]);
            sensorData.setDeviceId("park_" + PARK_IDS[0]);
            sensorData.setRecordedAt(LocalDateTime.now());

            JsonNode dataList = root.get("data");
            if (dataList != null && dataList.isArray()) {
                for (JsonNode item : dataList) {
                    String identifier = item.has("identifier") ? item.get("identifier").asText() : null;
                    String value = item.has("value") ? item.get("value").asText() : null;
                    if (identifier == null || value == null) {
                        log.debug("[OneNetFetch] 跳过无效字段: identifier={}, value={}", identifier, value);
                        continue;
                    }

                    switch (identifier) {
                        case "temperature" -> sensorData.setTemperature(new BigDecimal(value).setScale(2, RoundingMode.HALF_UP));
                        case "humidity" -> sensorData.setHumidity(new BigDecimal(value).setScale(2, RoundingMode.HALF_UP));
                        case "LightLux" -> sensorData.setLight(new BigDecimal(value).setScale(2, RoundingMode.HALF_UP));
                        // fan_power / led 是设备控制属性，不存入传感器数据表
                        default -> log.debug("[OneNetFetch] 未知字段: {} = {}", identifier, value);
                    }
                }
            }

            // 存入数据库（同时写入所有园区，确保切换园区后都能看到数据）
            for (Long parkId : PARK_IDS) {
                SensorData copy = new SensorData();
                copy.setParkId(parkId);
                copy.setDeviceId("park_" + parkId);
                copy.setRecordedAt(sensorData.getRecordedAt());
                copy.setTemperature(sensorData.getTemperature());
                copy.setHumidity(sensorData.getHumidity());
                copy.setLight(sensorData.getLight());
                sensorService.uploadData(copy);
            }
            log.info("[OneNetFetch] 数据存储成功! temperature={}, humidity={}, light={}, 已写入{}个园区",
                    sensorData.getTemperature(), sensorData.getHumidity(), sensorData.getLight(), PARK_IDS.length);

        } catch (Exception e) {
            log.error("[OneNetFetch] 拉取失败: {}", e.getMessage());
        }
    }

    /**
     * 生成 OneNET 产品鉴权 Authorization
     */
    private String generateAuthorization() {
        String version = "2022-05-01";
        String method = "sha1";
        String res = "products/" + PRODUCT_ID;
        long et = (System.currentTimeMillis() / 1000) + 3600; // 1小时后过期

        String signStr = et + "\n" + method + "\n" + res + "\n" + version;

        try {
            byte[] keyBytes = Base64.getDecoder().decode(ACCESS_KEY);
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA1");
            mac.init(new javax.crypto.spec.SecretKeySpec(keyBytes, "HmacSHA1"));
            byte[] signBytes = mac.doFinal(signStr.getBytes());
            String sign = Base64.getEncoder().encodeToString(signBytes);

            return "version=" + version
                    + "&res=" + URLEncoder.encode(res, java.nio.charset.StandardCharsets.UTF_8)
                    + "&et=" + et
                    + "&method=" + method
                    + "&sign=" + URLEncoder.encode(sign, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("Authorization生成失败", e);
        }
    }

    /**
     * 手动触发一次拉取（供外部调用测试）
     */
    public boolean fetchOnce() {
        try {
            fetchAndSave();
            return true;
        } catch (Exception e) {
            log.error("[OneNetFetch] 手动触发失败: {}", e.getMessage());
            return false;
        }
    }

    /**
     * 向 OneNET 设备下发属性命令（控制风扇等）
     * @param identifier 属性标识符，如 "fan_speed"
     * @param value     属性值，如 50（0-100转速）
     * @return 是否下发成功
     */
    public boolean sendPropertyCommand(String identifier, int value) {
        try {
            String auth = generateAuthorization();
            // OneNET 属性下发接口（文档中的标准接口）
            String url = BASE_URL + "/thingmodel/set-device-property";

            // 构造命令 JSON：{"product_id":"...", "device_name":"...", "params":{"identifier": value}}
            String jsonBody = String.format(
                    "{\"product_id\":\"%s\",\"device_name\":\"%s\",\"params\":{\"%s\":%d}}",
                    PRODUCT_ID, DEVICE_NAME, identifier, value);

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Authorization", auth)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .timeout(Duration.ofSeconds(15))
                    .build();

            HttpResponse<String> resp = client.send(request, HttpResponse.BodyHandlers.ofString());
            log.info("[OneNetCommand] 下发命令 identifier={} value={} 响应: {} {}",
                    identifier, value, resp.statusCode(), resp.body());
            return resp.statusCode() == 200;
        } catch (Exception e) {
            log.error("[OneNetCommand] 下发命令失败: {}", e.getMessage());
            return false;
        }
    }
}
