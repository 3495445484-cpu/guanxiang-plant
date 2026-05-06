package com.contest.guanxiangplant.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.contest.guanxiangplant.entity.ChatRecord;
import com.contest.guanxiangplant.mapper.ChatRecordMapper;
import com.contest.guanxiangplant.service.DeepSeekService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatRecordMapper chatRecordMapper;
    private final DeepSeekService deepSeekService;

    @Value("${deepseek.api-key:}")
    private String apiKey;

    private Long parseUserId(String userIdStr) {
        if (userIdStr == null || userIdStr.trim().isEmpty()) return null;
        try {
            return Long.parseLong(userIdStr.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 发送问题，获取 AI 回复
     */
    @PostMapping("/send")
    public Map<String, Object> send(@RequestBody Map<String, Object> params,
                                    @RequestHeader(value = "X-User-Id", required = false) String userIdStr) {
        Long userId = parseUserId(userIdStr);
        if (userId == null) {
            return Map.of("code", 401, "msg", "请先登录");
        }

        String question = params.get("question") != null ? params.get("question").toString() : "";
        if (question.trim().isEmpty()) {
            return Map.of("code", 400, "msg", "请输入问题内容");
        }

        Long parkId = params.get("parkId") != null ? Long.parseLong(params.get("parkId").toString()) : null;

        String answer = "";
        String key = (apiKey != null && !apiKey.isEmpty()) ? apiKey : System.getenv("DEEPSEEK_API_KEY");
        if (key.isEmpty()) {
            answer = "AI 服务未配置，请联系管理员设置 DeepSeek API Key。";
        } else {
            // 获取同园区最近10条对话作为上下文
            List<DeepSeekService.ChatMessage> history = buildContext(userId, parkId);
            answer = deepSeekService.chatWithContext(history, question, key);
        }

        // 保存记录
        ChatRecord record = new ChatRecord();
        record.setUserId(userId);
        record.setParkId(parkId);
        record.setQuestion(question);
        record.setAnswer(answer);
        record.setCreateTime(LocalDateTime.now());
        chatRecordMapper.insert(record);

        return Map.of("code", 200, "msg", "success", "data",
                Map.of("id", record.getId(), "question", question, "answer", answer,
                        "createTime", record.getCreateTime().toString()));
    }

    /**
     * 获取历史对话记录
     */
    @GetMapping("/history")
    public Map<String, Object> history(@RequestHeader(value = "X-User-Id", required = false) String userIdStr,
                                       @RequestParam(required = false) Long parkId,
                                       @RequestParam(defaultValue = "20") Integer limit) {
        Long userId = parseUserId(userIdStr);
        if (userId == null) {
            return Map.of("code", 401, "msg", "请先登录");
        }

        QueryWrapper<ChatRecord> qw = new QueryWrapper<>();
        qw.eq("user_id", userId);
        if (parkId != null) {
            qw.eq("park_id", parkId);
        }
        qw.orderByDesc("create_time");
        qw.last("LIMIT " + limit);

        List<ChatRecord> records = chatRecordMapper.selectList(qw);
        List<Map<String, Object>> data = records.stream().map(r -> {
            Map<String, Object> m = new java.util.HashMap<>();
            m.put("id", r.getId());
            m.put("question", r.getQuestion() != null ? r.getQuestion() : "");
            m.put("answer", r.getAnswer() != null ? r.getAnswer() : "");
            m.put("createTime", r.getCreateTime() != null ? r.getCreateTime().toString() : "");
            return m;
        }).collect(java.util.stream.Collectors.toList());

        return Map.of("code", 200, "msg", "success", "data", data);
    }

    /**
     * 构建上下文（最近 N 轮对话）
     */
    private List<DeepSeekService.ChatMessage> buildContext(Long userId, Long parkId) {
        QueryWrapper<ChatRecord> qw = new QueryWrapper<>();
        qw.eq("user_id", userId);
        if (parkId != null) qw.eq("park_id", parkId);
        qw.orderByDesc("create_time");
        qw.last("LIMIT 10");

        List<ChatRecord> records = chatRecordMapper.selectList(qw);
        Collections.reverse(records); // 从旧到新

        List<DeepSeekService.ChatMessage> history = new ArrayList<>();
        for (ChatRecord r : records) {
            history.add(new DeepSeekService.ChatMessage("user", r.getQuestion()));
            history.add(new DeepSeekService.ChatMessage("assistant", r.getAnswer()));
        }
        return history;
    }
}
