package com.contest.guanxiangplant.controller;

import org.springframework.web.bind.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

@RestController
@RequestMapping("/api/asr")
public class AsrController {

    private static final String TMP_DIR = "/tmp/asr/";
    private static final String TOKEN_URL = "https://aip.baidubce.com/oauth/2.0/token";
    private static final String ASR_URL = "https://vop.baidu.com/server_api";

    // 百度 ASR 凭证（与 TTS 共用同一套百度账号）
    private static final String API_KEY = "7ALHm9GUVnnGxwKTkashcaZc";
    private static final String SECRET_KEY = "4UA4HXNGATWxzRDFxNN8DkvTY5RqlYnw";

    private static String cachedToken = null;
    private static long tokenExpireTime = 0;

    @PostMapping("/recognize")
    public Map<String, Object> recognize(@RequestParam("file") MultipartFile file) {
        try {
            // 权限检查
            if (file == null || file.isEmpty()) {
                return Map.of("code", 400, "msg", "音频文件不能为空");
            }

            // 保存临时文件
            new File(TMP_DIR).mkdirs();
            String uuid = UUID.randomUUID().toString();
            String ext = getFileExtension(file.getOriginalFilename());
            String tmpPath = TMP_DIR + uuid + ext;
            Files.write(Path.of(tmpPath), file.getBytes());

            // 获取 access token
            String token = getOrRefreshToken();
            if (token == null) {
                new File(tmpPath).delete();
                return Map.of("code", 500, "msg", "百度token获取失败");
            }

            // 读取音频数据
            byte[] audioData = Files.readAllBytes(Path.of(tmpPath));

            // 构造 ASR 请求体
            String jsonBody = "{\"format\":\"" + getFormat(ext) + "\",\"rate\":16000,"
                    + "\"dev_pid\":1537,\"channel\":1,\"token\":\"" + token + "\","
                    + "\"cuid\":\"guanxiang001\",\"len\":" + audioData.length + ","
                    + "\"speech\":\"" + Base64.getEncoder().encodeToString(audioData) + "\"}";

            HttpClient client = HttpClient.newHttpClient();
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(ASR_URL))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .timeout(Duration.ofSeconds(15))
                    .build();

            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());

            // 清理临时文件
            new File(tmpPath).delete();

            if (resp.statusCode() != 200) {
                return Map.of("code", 500, "msg", "ASR请求失败: " + resp.statusCode());
            }

            String body = resp.body();
            // 解析百度返回的 JSON
            String text = extractBaiduResult(body);
            if (text != null) {
                return Map.of("code", 200, "msg", "success",
                        "data", Map.of("text", text));
            } else {
                String errMsg = extractErrMsg(body);
                return Map.of("code", 500, "msg", "识别失败: " + errMsg);
            }

        } catch (Exception e) {
            return Map.of("code", 500, "msg", "语音识别异常: " + e.getMessage());
        }
    }

    /**
     * 获取百度 access token（带缓存）
     */
    private String getOrRefreshToken() throws Exception {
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
        if (resp.statusCode() != 200) return null;

        String accessToken = extractJsonField(resp.body(), "access_token");
        String expiresIn = extractJsonField(resp.body(), "expires_in");

        if (accessToken == null || accessToken.isEmpty()) return null;

        int expireSeconds = 2592000;
        try { expireSeconds = Integer.parseInt(expiresIn); } catch (Exception ignored) {}

        cachedToken = accessToken;
        tokenExpireTime = System.currentTimeMillis() + expireSeconds * 1000L;
        return cachedToken;
    }

    private String extractJsonField(String json, String field) {
        try {
            int idx = json.indexOf("\"" + field + "\"");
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

    private String extractBaiduResult(String json) {
        try {
            // 百度成功返回: {"err_no":0,"err_msg":"success.","result":["识别文本"]}
            int errNoIdx = json.indexOf("\"err_no\"");
            if (errNoIdx < 0) return null;
            int colon = json.indexOf(":", errNoIdx);
            int comma = json.indexOf(",", colon);
            String errNo = json.substring(colon + 1, comma > 0 ? comma : json.length()).trim();
            if (!"0".equals(errNo)) return null;

            int resultIdx = json.indexOf("\"result\"");
            if (resultIdx < 0) return null;
            int bracketStart = json.indexOf("[", resultIdx);
            int bracketEnd = json.indexOf("]", resultIdx);
            if (bracketStart < 0 || bracketEnd < 0) return null;
            String result = json.substring(bracketStart + 1, bracketEnd).trim();
            if (result.startsWith("\"")) result = result.substring(1);
            if (result.endsWith("\"")) result = result.substring(0, result.length() - 1);
            return result;
        } catch (Exception e) {
            return null;
        }
    }

    private String extractErrMsg(String json) {
        try {
            int idx = json.indexOf("\"err_msg\"");
            if (idx < 0) return json;
            int colon = json.indexOf(":", idx);
            int start = json.indexOf("\"", colon);
            int end = json.indexOf("\"", start + 1);
            return json.substring(start + 1, end);
        } catch (Exception e) {
            return json;
        }
    }

    private String getFileExtension(String filename) {
        if (filename == null) return ".silk";
        int idx = filename.lastIndexOf('.');
        if (idx < 0) return ".silk";
        String ext = filename.substring(idx).toLowerCase();
        // 微信小程序录音silk格式转pcm需要处理
        if (ext.equals(".silk") || ext.equals(".slk")) return ".silk";
        if (ext.equals(".mp3") || ext.equals(".amr") || ext.equals(".aac")) return ext;
        return ".silk";
    }

    private String getFormat(String ext) {
        return switch (ext.toLowerCase()) {
            case ".mp3" -> "mp3";
            case ".amr" -> "amr";
            case ".silk", ".slk" -> "silk";
            case ".pcm" -> "pcm";
            case ".wav" -> "wav";
            default -> "silk";
        };
    }
}