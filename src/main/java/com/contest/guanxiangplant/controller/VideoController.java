package com.contest.guanxiangplant.controller;

import com.contest.guanxiangplant.entity.Park;
import com.contest.guanxiangplant.service.ParkService;
import com.contest.guanxiangplant.utils.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 实时视频页面接口
 * 提供：园区信息、摄像头数据、4个设备卡片数据
 */
@RestController
@RequestMapping("/api/video")
public class VideoController {

    @Autowired
    private ParkService parkService;

    private static final String VIDEO_URL = "http://119.23.56.221/guanxiang.mp4";

    @Value("${video.file.path:/home/ljy/static/guanxiang.mp4}")
    private String videoFilePath;

    /**
     * 视频流接口（支持 Range 断点续传，video 组件必需）
     * GET /api/video/stream
     */
    @GetMapping("/stream")
    public void streamVideo(HttpServletRequest request, HttpServletResponse response) {
        // 优先使用本地文件，不存在则 fallback 到远程 URL
        File videoFile = new File(videoFilePath);
        String videoPath;
        if (videoFile.exists()) {
            videoPath = videoFilePath;
        } else {
            // 下载到临时文件再流式发送（避免重定向导致 video 组件失败）
            try {
                Path tempFile = Paths.get("/tmp/guanxiang_stream.mp4");
                if (!Files.exists(tempFile)) {
                    java.nio.file.Files.copy(
                        new java.net.URL(VIDEO_URL).openStream(),
                        tempFile,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING
                    );
                }
                videoPath = tempFile.toString();
            } catch (Exception e) {
                response.setStatus(500);
                return;
            }
        }

        try (RandomAccessFile raf = new RandomAccessFile(videoPath, "r");
             OutputStream out = response.getOutputStream()) {

            long fileSize = raf.length();
            String rangeHeader = request.getHeader("Range");

            if (rangeHeader == null) {
                // 无 Range：返回完整文件
                response.setContentType("video/mp4");
                response.setHeader("Content-Length", String.valueOf(fileSize));
                response.setHeader("Accept-Ranges", "bytes");
                response.setStatus(200);
                raf.seek(0);
                copyStream(raf, out);
            } else {
                // 有 Range：解析并返回指定片段
                String[] ranges = rangeHeader.replace("bytes=", "").split("-");
                long start = ranges[0].isEmpty() ? 0 : Long.parseLong(ranges[0]);
                long end = ranges[1].isEmpty() ? fileSize - 1 : Long.parseLong(ranges[1]);
                end = Math.min(end, fileSize - 1);
                final long contentLength = end - start + 1;

                response.setStatus(206);
                response.setContentType("video/mp4");
                response.setHeader("Content-Length", String.valueOf(contentLength));
                response.setHeader("Content-Range", "bytes " + start + "-" + end + "/" + fileSize);
                response.setHeader("Accept-Ranges", "bytes");
                response.setHeader("Cache-Control", "no-cache");

                raf.seek(start);
                copyStreamWithLimit(raf, out, contentLength);
            }
        } catch (Exception e) {
            try { response.setStatus(500); } catch (Exception ignored) {}
        }
    }

    private void copyStream(RandomAccessFile raf, OutputStream out) throws IOException {
        byte[] buf = new byte[8192];
        int len;
        while ((len = raf.read(buf)) != -1) {
            out.write(buf, 0, len);
        }
        out.flush();
    }

    private void copyStreamWithLimit(RandomAccessFile raf, OutputStream out, long limit) throws IOException {
        byte[] buf = new byte[8192];
        long remaining = limit;
        int len;
        while (remaining > 0 && (len = raf.read(buf)) != -1) {
            int write = (int) Math.min(len, remaining);
            out.write(buf, 0, write);
            remaining -= write;
        }
        out.flush();
    }


    /**
     * 获取视频页面完整数据
     * GET /api/video/page?parkId=01
     */
    @GetMapping("/page")
    public Result getVideoPage(
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestParam(value = "parkId", required = false) String parkId) {
        if (userId == null) userId = 1L;
        if (parkId == null) parkId = "01";

        Map<String, Object> data = new LinkedHashMap<>();

        // 园区信息
        String gardenName = getGardenNameById(parkId);
        data.put("gardenName", gardenName);

        // 摄像头信息
        Map<String, Object> camera = new LinkedHashMap<>();
        camera.put("id", parkId);
        camera.put("name", parkId + " 号摄像头 - " + gardenName.split(" - ")[1]);
        camera.put("status", "在线");
        camera.put("videoSrc", VIDEO_URL);
        data.put("camera", camera);

        // 当前时间（模拟REC时间）
        String recTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        data.put("currentTime", recTime);

        // 4个设备卡片数据
        data.put("irrigation", buildIrrigationData(parkId));
        data.put("fertilizer", buildFertilizerData(parkId));
        data.put("ventilation", buildVentilationData(parkId));
        data.put("light", buildLightData(parkId));

        // 园区列表
        List<Park> parks = parkService.getByUserId(userId);
        List<Map<String, Object>> parkList = new ArrayList<>();
        for (Park p : parks) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", String.valueOf(p.getId()));
            String name = p.getName();
            // 格式化名称：去除前缀数字空格，保持"号园区 - xxx"格式
            name = formatParkName(name);
            item.put("name", name);
            parkList.add(item);
        }
        if (parkList.isEmpty()) {
            parkList.add(Map.of("id", "01", "name", "01 号园区 - 核心育苗区"));
            parkList.add(Map.of("id", "02", "name", "02 号园区 - 科技种植区"));
            parkList.add(Map.of("id", "03", "name", "03 号园区 - 古树保护区"));
        }
        data.put("parkList", parkList);

        return Result.success(data);
    }

    /**
     * 切换园区
     * POST /api/video/switchPark
     * Body: { "gardenId": "01" }
     */
    @PostMapping("/switchPark")
    public Result switchPark(@RequestBody Map<String, Object> params,
                             @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        if (userId == null) userId = 1L;
        String gardenId = params.get("gardenId") != null ? params.get("gardenId").toString() : "01";

        Map<String, Object> data = new LinkedHashMap<>();
        String gardenName = getGardenNameById(gardenId);
        data.put("gardenName", gardenName);

        Map<String, Object> camera = new LinkedHashMap<>();
        camera.put("id", gardenId);
        camera.put("name", gardenId + " 号摄像头 - " + gardenName.split(" - ")[1]);
        camera.put("status", "在线");
        camera.put("videoSrc", VIDEO_URL);
        data.put("camera", camera);

        data.put("irrigation", buildIrrigationData(gardenId));
        data.put("fertilizer", buildFertilizerData(gardenId));
        data.put("ventilation", buildVentilationData(gardenId));
        data.put("light", buildLightData(gardenId));

        return Result.success(data);
    }

    /**
     * 设备控制（滑块调整）
     * POST /api/video/deviceControl
     * Body: { "deviceKey": "irrigation", "value": 65 }
     */
    @PostMapping("/deviceControl")
    public Result deviceControl(@RequestBody Map<String, Object> params,
                                @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        String deviceKey = params.get("deviceKey") != null ? params.get("deviceKey").toString() : "";
        Object valueObj = params.get("value");
        int value = valueObj != null ? Integer.parseInt(valueObj.toString()) : 0;

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deviceKey", deviceKey);
        result.put("value", value);
        result.put("success", true);
        result.put("message", "设置成功");

        return Result.success(result);
    }

    // ==================== 私有方法 ====================

    private String getGardenNameById(String parkId) {
        return switch (parkId) {
            case "01" -> "01 号园区 - 核心育苗区";
            case "02" -> "02 号园区 - 科技种植区";
            case "03" -> "03 号园区 - 古树保护区";
            default -> parkId + " 号园区";
        };
    }

    private String formatParkName(String name) {
        // 统一格式：确保有空格，如"01号园区" → "01 号园区"
        if (name != null && name.length() >= 2) {
            char c1 = name.charAt(0);
            char c2 = name.charAt(1);
            if (Character.isDigit(c1) && Character.isDigit(c2) && name.charAt(2) == '号') {
                return c1 + "" + c2 + " " + name.substring(2);
            }
            if (Character.isDigit(c1) && name.charAt(1) == '号') {
                return c1 + " " + name.substring(1);
            }
        }
        return name;
    }

    private Map<String, Object> buildIrrigationData(String parkId) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("on", true);
        d.put("auto", true);
        d.put("currentHumidity", 42);
        d.put("flow", 65);
        d.put("targetFlow", 65);
        return d;
    }

    private Map<String, Object> buildFertilizerData(String parkId) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("on", true);
        d.put("auto", true);
        d.put("ec", 1.2);
        d.put("ph", 6.2);
        d.put("amount", 30);
        d.put("targetAmount", 30);
        return d;
    }

    private Map<String, Object> buildVentilationData(String parkId) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("on", true);
        d.put("auto", true);
        d.put("status", "运行正常");
        d.put("rpm", 40);
        d.put("targetRpm", 40);
        return d;
    }

    private Map<String, Object> buildLightData(String parkId) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("on", true);
        d.put("auto", true);
        d.put("status", "环境稳定");
        d.put("brightness", 850);
        d.put("targetBrightness", 850);
        return d;
    }
}
