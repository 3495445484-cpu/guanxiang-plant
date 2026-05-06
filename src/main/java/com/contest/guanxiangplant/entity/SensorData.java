package com.contest.guanxiangplant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("sensor_data")
public class SensorData {
    
    @TableId(type = IdType.AUTO)
    private Long id;
    
    /** 设备ID */
    private String deviceId;

    /** 所属园区ID */
    private Long parkId;
    
    /** 土壤水分 % */
    private BigDecimal soilMoisture;
    
    /** pH值 */
    private BigDecimal soilPh;
    
    /** 氮 mg/kg */
    private BigDecimal nitrogen;
    
    /** 磷 mg/kg */
    private BigDecimal phosphorus;
    
    /** 钾 mg/kg */
    private BigDecimal potassium;

    /** 空气温度 ℃ */
    private BigDecimal temperature;

    /** 空气湿度 % */
    private BigDecimal humidity;

    /** 光照度 Lux */
    private BigDecimal light;

    /** 记录时间 */
    private LocalDateTime recordedAt;
}
