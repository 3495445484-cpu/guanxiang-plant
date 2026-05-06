package com.contest.guanxiangplant.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.contest.guanxiangplant.entity.WeatherRecord;
import com.contest.guanxiangplant.mapper.WeatherRecordMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class WeatherService {

    private final WeatherRecordMapper weatherRecordMapper;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // 东莞大岭山镇坐标
    private static final String LAT = "22.90";
    private static final String LON = "113.88";

    /**
     * 手动记录一次天气（供外部调用）
     */
    public boolean recordWeather() {
        try {
            WeatherData data = fetchFromOpenMeteo();
            WeatherRecord record = new WeatherRecord();
            record.setTemperature(data.temperature);
            record.setHumidity(data.humidity);
            record.setLightIntensity(data.lightIntensity);
            record.setWeatherDesc(data.description);
            record.setRecordTime(LocalDateTime.now());
            record.setCreatedAt(LocalDateTime.now());
            weatherRecordMapper.insert(record);

            return true;
        } catch (Exception e) {

            return false;
        }
    }

    /**
     * 获取最近的天气记录
     */
    public WeatherRecord getLatest() {
        QueryWrapper<WeatherRecord> q = new QueryWrapper<>();
        q.orderByDesc("record_time").last("LIMIT 1");
        List<WeatherRecord> list = weatherRecordMapper.selectList(q);
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 获取最近 N 条记录
     */
    public List<WeatherRecord> getRecent(int limit) {
        QueryWrapper<WeatherRecord> q = new QueryWrapper<>();
        q.orderByDesc("record_time").last("LIMIT " + limit);
        return weatherRecordMapper.selectList(q);
    }

    /**
     * 每小时自动记录一次（Spring cron）
     * 每小时第 5 分钟执行，如 01:05, 02:05, 03:05 ...
     */
    @Scheduled(cron = "0 5 * * * *")
    public void autoRecord() {

        recordWeather();
    }

    private WeatherData fetchFromOpenMeteo() throws Exception {
        String url = String.format(
            "https://api.open-meteo.com/v1/forecast?latitude=%s&longitude=%s&current=temperature_2m,relative_humidity_2m,weather_code&daily=sunshine_duration&timezone=Asia/Shanghai&forecast_days=1",
            LAT, LON
        );

        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .GET()
                .timeout(Duration.ofSeconds(15))
                .build();

        HttpResponse<String> resp = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) throw new RuntimeException("API返回:" + resp.statusCode());

        JsonNode root = objectMapper.readTree(resp.body());
        JsonNode current = root.get("current");

        BigDecimal temp = new BigDecimal(current.get("temperature_2m").asText()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal hum = new BigDecimal(current.get("relative_humidity_2m").asText()).setScale(2, RoundingMode.HALF_UP);
        int weatherCode = current.get("weather_code").asInt();
        String desc = weatherCodeDesc(weatherCode);

        // 光照：取昨日日照时长（秒）-> 估算平均 lux
        BigDecimal lightIntensity = BigDecimal.valueOf(30000); // 白天默认值
        try {
            JsonNode daily = root.get("daily");
            if (daily != null && daily.has("sunshine_duration")) {
                JsonNode durations = daily.get("sunshine_duration");
                if (durations != null && durations.size() > 0) {
                    double seconds = durations.get(0).asDouble();
                    // 日照秒数转估算平均lux (假设12小时日照)
                    double lux = seconds / 43200.0 * 100000.0;
                    lightIntensity = BigDecimal.valueOf(lux).setScale(2, RoundingMode.HALF_UP);
                }
            }
        } catch (Exception ignored) {}

        return new WeatherData(temp, hum, lightIntensity, desc);
    }

    private String weatherCodeDesc(int code) {
        Map<Integer, String> map = new LinkedHashMap<>();
        map.put(0, "晴");
        map.put(1, "晴间多云");
        map.put(2, "多云");
        map.put(3, "阴");
        map.put(45, "雾");
        map.put(48, "雾凇");
        map.put(51, "小毛毛雨");
        map.put(53, "中毛毛雨");
        map.put(55, "大毛毛雨");
        map.put(61, "小雨");
        map.put(63, "中雨");
        map.put(65, "大雨");
        map.put(71, "小雪");
        map.put(73, "中雪");
        map.put(75, "大雪");
        map.put(77, "雪粒");
        map.put(80, "阵雨");
        map.put(81, "中阵雨");
        map.put(82, "强阵雨");
        map.put(85, "阵雪");
        map.put(86, "强阵雪");
        map.put(95, "雷暴");
        map.put(96, "雷暴冰雹");
        map.put(99, "强雷暴冰雹");
        return map.getOrDefault(code, "未知(" + code + ")");
    }

    private record WeatherData(BigDecimal temperature, BigDecimal humidity, BigDecimal lightIntensity, String description) {}
}
