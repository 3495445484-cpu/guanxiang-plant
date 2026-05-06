package com.contest.guanxiangplant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("weather_record")
public class WeatherRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private BigDecimal temperature;
    private BigDecimal humidity;
    private BigDecimal lightIntensity;
    private String weatherDesc;
    private LocalDateTime recordTime;
    private LocalDateTime createdAt;
}
