package com.contest.guanxiangplant.controller;

import com.contest.guanxiangplant.service.LLMAgentService;
import com.contest.guanxiangplant.service.SmartAgentService;
import com.contest.guanxiangplant.utils.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * DeepSeek LLM 智能体控制接口
 * 
 * POST /api/agent/llm/enable/{parkId}     - 开启LLM智能体
 * POST /api/agent/llm/disable/{parkId}    - 关闭LLM智能体
 * GET  /api/agent/llm/status/{parkId}     - 查询状态
 * POST /api/agent/llm/trigger/{parkId}    - 手动触发一次决策
 */
@RestController
@RequestMapping("/api/agent/llm")
@RequiredArgsConstructor
public class LLMAgentController {

    private final LLMAgentService llmAgentService;
    private final SmartAgentService smartAgentService;

    /**
     * 开启 LLM 智能体（同时联动所有设备进入自动托管）
     */
    @PostMapping("/enable/{parkId}")
    public Result enable(@PathVariable Long parkId) {
        llmAgentService.enable(parkId);
        smartAgentService.setAllDevicesAuto(parkId, true);
        return Result.success(Map.of("enabled", true, "message", "LLM智能体已开启，将持续优化设备参数"));
    }

    /**
     * 关闭 LLM 智能体（同时联动所有设备退出自动托管）
     */
    @PostMapping("/disable/{parkId}")
    public Result disable(@PathVariable Long parkId) {
        llmAgentService.disable(parkId);
        smartAgentService.setAllDevicesAuto(parkId, false);
        return Result.success(Map.of("enabled", false, "message", "LLM智能体已关闭"));
    }

    /**
     * 查询 LLM 智能体状态
     */
    @GetMapping("/status/{parkId}")
    public Result status(@PathVariable Long parkId) {
        boolean enabled = llmAgentService.isEnabled(parkId);
        return Result.success(Map.of("enabled", enabled));
    }

    /**
     * 手动触发一次 LLM 决策执行
     */
    @PostMapping("/trigger/{parkId}")
    public Result trigger(@PathVariable Long parkId) {
        String msg = llmAgentService.triggerOnce(parkId);
        return Result.success(Map.of("message", msg));
    }
}
