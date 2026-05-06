package com.contest.guanxiangplant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("device_auto_config")
public class DeviceAutoConfig {
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 园区ID */
    private Long parkId;

    /** 设备标识: led, fan_power */
    private String deviceKey;

    /** 是否启用自动托管 */
    private Boolean autoEnabled;

    /** 触发阈值（温度或光照），-1 表示使用园区默认阈值 */
    private Double threshold;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
