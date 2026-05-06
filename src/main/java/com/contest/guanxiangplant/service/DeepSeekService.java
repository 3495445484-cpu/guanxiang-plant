package com.contest.guanxiangplant.service;

// AI辅助生成：DeepSeek-R3网页版，2026年4月12日

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;

@Service
public class DeepSeekService {

    private static final String API_URL = "https://api.deepseek.com/chat/completions";
    private static final String MODEL = "deepseek-chat";

    private static final String SYSTEM_PROMPT = "你是莞香智慧种植系统的AI农事助理，擅长解答土壤健康、病虫害管理、灌溉优化、园区切换、数据异常、预警值修改等种植相关问题。你需要结合用户所在园区的实际数据（如温度、湿度、光照等传感器数据）给出精准、实用的建议。回答要亲切友好，像一个懂农业的贴心管家。";

    private static final ObjectMapper objectMapper = new ObjectMapper();

    public String chat(String question, String apiKey) {
        return chatWithContext(Collections.emptyList(), question, apiKey);
    }

    public String chatWithContext(List<ChatMessage> history, String question, String apiKey) {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(30))
                    .build();

            List<Map<String, String>> messages = new ArrayList<>();
            messages.add(Map.of("role", "system", "content", SYSTEM_PROMPT));
            for (ChatMessage msg : history) {
                messages.add(Map.of("role", msg.getRole(), "content", msg.getContent()));
            }
            messages.add(Map.of("role", "user", "content", question));

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", MODEL);
            body.put("messages", messages);
            body.put("temperature", 0.7);
            body.put("max_tokens", 1000);

            String jsonBody = objectMapper.writeValueAsString(body);


            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .timeout(Duration.ofSeconds(60))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                return parseAnswer(response.body());
            } else {
                return "抱歉，AI 服务暂时不可用，请稍后再试。（错误码：" + response.statusCode() + "）";
            }
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            return "暂时无法连接 AI 助手，请检查网络后重试。";
        } catch (Exception e) {
            return "AI 回答生成失败，请稍后再试。";
        }
    }

    private String parseAnswer(String jsonResponse) {
        try {
            com.fasterxml.jackson.databind.JsonNode node = objectMapper.readTree(jsonResponse);
            com.fasterxml.jackson.databind.JsonNode choices = node.get("choices");
            if (choices != null && choices.isArray() && choices.size() > 0) {
                com.fasterxml.jackson.databind.JsonNode msg = choices.get(0).get("message");
                if (msg != null) {
                    com.fasterxml.jackson.databind.JsonNode content = msg.get("content");
                    if (content != null) return content.asText();
                }
            }
            return "抱歉，AI 回答格式异常。";
        } catch (Exception e) {
            return "抱歉，回答解析失败。";
        }
    }

    @Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class ChatMessage {
        private String role;
        private String content;
    }
}
