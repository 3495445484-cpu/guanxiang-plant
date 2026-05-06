package com.contest.guanxiangplant.controller;

import org.springframework.web.bind.annotation.*;
import org.springframework.beans.factory.annotation.Value;

import java.io.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.*;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.*;

@RestController
@RequestMapping("/api/tts")
public class TtsController {

    private static final String TMP_DIR = "/tmp/tts/";

    // 百度 API 凭证
    private static final String API_KEY = "7ALHm9GUVnnGxwKTkashcaZc";
    private static final String SECRET_KEY = "4UA4HXNGATWxzRDFxNN8DkvTY5RqlYnw";

    // 百度 TTS 接口
    private static final String TOKEN_URL = "https://aip.baidubce.com/oauth/2.0/token";
    private static final String TTS_URL = "https://tsn.baidu.com/text2audio";

    // 访问凭证缓存（有效期约30天）
    private static String cachedToken = null;
    private static long tokenExpireTime = 0;

    @PostMapping("/speak")
    public String speak(@RequestBody String text) {
        try {
            // 清理文本
            String clean = text.trim().replace("\"", "").replace("'", "").replace("\n", " ").replace("\r", " ");
            if (clean.isEmpty()) {
                return "{\"code\":400,\"msg\":\"文本不能为空\"}";
            }

            // 获取或刷新百度 access token
            String token = getOrRefreshToken();
            if (token == null) {
                return "{\"code\":500,\"msg\":\"百度token获取失败\"}";
            }

            // 确保目录存在，清理旧文件
            new File(TMP_DIR).mkdirs();
            File dir = new File(TMP_DIR);
            File[] files = dir.listFiles((d, n) -> n.endsWith(".mp3"));
            if (files != null && files.length > 50) {
                java.util.Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                for (int i = 0; i < files.length - 50; i++) files[i].delete();
            }

            String filename = UUID.randomUUID().toString();
            String mp3Path = TMP_DIR + filename + ".mp3";

            // 调用百度 TTS API（cuid=设备唯一标识，per=0女声，spd=9语速快）
            String ttsUrl = TTS_URL + "?tok=" + token
                    + "&tex=" + URLEncoder.encode(clean, java.nio.charset.StandardCharsets.UTF_8)
                    + "&lan=zh&ctp=1&spd=9&pit=5&vol=9&per=0&aue=3&cuid=guanxiang001";

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

            HttpRequest ttsReq = HttpRequest.newBuilder()
                    .uri(URI.create(ttsUrl))
                    .header("Accept", "audio/mp3")
                    .GET()
                    .timeout(Duration.ofSeconds(15))
                    .build();

            HttpResponse<byte[]> resp = client.send(ttsReq, HttpResponse.BodyHandlers.ofByteArray());

            if (resp.statusCode() != 200) {
                return "{\"code\":500,\"msg\":\"百度TTS请求失败: " + resp.statusCode() + "\"}";
            }

            byte[] body = resp.body();
            // 百度返回错误时body是JSON，需要判断
            if (body.length < 1000) {
                String respText = new String(body, java.nio.charset.StandardCharsets.UTF_8);
                if (respText.contains("err_no") || respText.contains("error")) {
                    return "{\"code\":500,\"msg\":\"百度TTS合成失败: " + respText + "\"}";
                }
            }

            // 写入MP3文件
            Files.write(Path.of(mp3Path), body);

            return "{\"code\":200,\"data\":\"/tts/" + filename + ".mp3\"}";

        } catch (Exception e) {
            return "{\"code\":500,\"msg\":\"语音合成异常:" + e.getMessage() + "\"}";
        }
    }

    /**
     * 获取百度 access token（带缓存，30天有效期）
     */
    private String getOrRefreshToken() throws Exception {
        // 缓存有效则直接返回
        if (cachedToken != null && System.currentTimeMillis() < tokenExpireTime - 60000) {
            return cachedToken;
        }

        String tokenUrl = TOKEN_URL + "?grant_type=client_credentials"
                + "&client_id=" + API_KEY
                + "&client_secret=" + SECRET_KEY;

        HttpClient client = HttpClient.newHttpClient();
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(tokenUrl))
                .header("Accept", "application/json")
                .GET()
                .timeout(Duration.ofSeconds(10))
                .build();

        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());

        if (resp.statusCode() != 200) {
            return null;
        }

        String body = resp.body();
        // 简单解析 access_token 和 expires_in
        String accessToken = extractJsonField(body, "access_token");
        String expiresIn = extractJsonField(body, "expires_in");

        if (accessToken == null || accessToken.isEmpty()) {
            return null;
        }

        int expireSeconds = 2592000; // 默认30天
        try { expireSeconds = Integer.parseInt(expiresIn); } catch (Exception ignored) {}

        cachedToken = accessToken;
        tokenExpireTime = System.currentTimeMillis() + expireSeconds * 1000L;

        return cachedToken;
    }

    private String extractJsonField(String json, String field) {
        try {
            String search = "\"" + field + "\"";
            int idx = json.indexOf(search);
            if (idx < 0) return null;
            int colon = json.indexOf(":", idx);
            int start = json.indexOf("\"", colon);
            int end = json.indexOf("\"", start + 1);
            if (start < 0 || end < 0) return null;
            return json.substring(start + 1, end);
        } catch (Exception e) {
            return null;
        }
    }
}
