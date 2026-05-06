package com.contest.guanxiangplant.controller;

import com.contest.guanxiangplant.entity.Park;
import com.contest.guanxiangplant.service.ParkService;
import com.contest.guanxiangplant.utils.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/park")
@RequiredArgsConstructor
public class ParkController {

    @Autowired
    private ParkService parkService;

    /**
     * 获取园区列表（返回所有园区）
     */
    @GetMapping("/list")
    public Result list() {
        List<Park> list = parkService.getAll();
        return Result.success(list);
    }

    /**
     * 新增园区
     * 返回该用户的完整园区列表（原有 + 新增），确保前端列表完整
     */
    @PostMapping("/add")
    public Result add(@RequestBody Park park,
                      @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        if (userId == null) userId = 1L;
        park.setUserId(userId);
        // 校验名称唯一性
        Park exist = parkService.getByName(park.getName(), userId);
        if (exist != null) {
            return Result.error(400, "园区名称已存在");
        }
        parkService.add(park);
        // 返回完整列表（已按 id 升序排列）
        List<Park> fullList = parkService.getByUserId(userId);
        return Result.success(fullList);
    }

    /**
     * 查询单个园区
     */
    @GetMapping("/{id}")
    public Result getById(@PathVariable Long id) {
        Park park = parkService.getById(id);
        return Result.success(park);
    }

    /**
     * 更新园区
     */
    @PostMapping("/update")
    public Result update(@RequestBody Park park) {
        Park updated = parkService.update(park);
        return Result.success(updated);
    }

    /**
     * 删除园区
     */
    @PostMapping("/delete/{id}")
    public Result delete(@PathVariable Long id) {
        parkService.delete(id);
        return Result.success(null);
    }

    /**
     * 批量删除园区
     * 接收 Long[] ids
     */
    @PostMapping("/batch-delete")
    public Result batchDelete(@RequestBody java.util.Map<String, Object> params) {
        Object idsObj = params.get("ids");
        if (idsObj == null) {
            return Result.error(400, "请选择要删除的园区");
        }
        List<Long> ids;
        try {
            if (idsObj instanceof List) {
                ids = ((List<?>) idsObj).stream().mapToLong(v -> {
                    if (v instanceof Number) return ((Number) v).longValue();
                    return Long.parseLong(v.toString());
                }).boxed().toList();
            } else {
                return Result.error(400, "参数格式错误");
            }
        } catch (Exception e) {
            return Result.error(400, "园区ID格式错误");
        }
        if (ids.isEmpty()) {
            return Result.error(400, "请选择要删除的园区");
        }
        parkService.batchDelete(ids);
        return Result.success(null);
    }

    /**
     * 切换园区（返回园区完整信息）
     */
    @PostMapping("/switch")
    public Result switchPark(@RequestBody java.util.Map<String, Object> params,
                             @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        if (userId == null) userId = 1L;
        Object gidObj = params.get("gardenId");
        Long gardenId = null;
        if (gidObj != null) {
            try { gardenId = Long.parseLong(gidObj.toString()); } catch (Exception ignored) {}
        }
        if (gardenId == null) {
            return Result.error(400, "园区ID无效");
        }
        Park park = parkService.getById(gardenId);
        if (park == null) {
            return Result.error(404, "园区不存在");
        }
        return Result.success(java.util.Map.of(
                "gardenId", String.valueOf(park.getId()),
                "gardenName", park.getName(),
                "isSelected", true
        ));
    }

    /**
     * 获取园区列表（含选中状态）
     */
    @GetMapping("/gardenList")
    public Result gardenList(@RequestHeader(value = "X-User-Id", required = false) Long userId,
                            @RequestParam(value = "currentId", required = false) Long currentId) {
        if (userId == null) userId = 1L;
        List<Park> list = parkService.getByUserId(userId);
        List<java.util.Map<String, Object>> gardenList = new java.util.ArrayList<>();
        for (Park park : list) {
            java.util.Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("gardenId", String.valueOf(park.getId()));
            item.put("gardenName", park.getName());
            item.put("address", park.getAddress() != null ? park.getAddress() : "");
            item.put("isSelected", park.getId().equals(currentId));
            gardenList.add(item);
        }
        return Result.success(java.util.Map.of("gardenList", gardenList));
    }
}
