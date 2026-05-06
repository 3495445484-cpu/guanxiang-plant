package com.contest.guanxiangplant.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.LocalDateTime;

@TableName("park")
public class Park {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String address;
    private String description;
    private Long userId;
    private Integer humidityWarnThreshold;
    private Integer humidityCritThreshold;
    private Integer tempWarnThreshold;
    private Integer tempCritThreshold;
    private Double lightWarnThreshold;
    private Double lightCritThreshold;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public Integer getHumidityWarnThreshold() { return humidityWarnThreshold; }
    public void setHumidityWarnThreshold(Integer v) { this.humidityWarnThreshold = v; }
    public Integer getHumidityCritThreshold() { return humidityCritThreshold; }
    public void setHumidityCritThreshold(Integer v) { this.humidityCritThreshold = v; }
    public Integer getTempWarnThreshold() { return tempWarnThreshold; }
    public void setTempWarnThreshold(Integer v) { this.tempWarnThreshold = v; }
    public Integer getTempCritThreshold() { return tempCritThreshold; }
    public void setTempCritThreshold(Integer v) { this.tempCritThreshold = v; }
    public Double getLightWarnThreshold() { return lightWarnThreshold; }
    public void setLightWarnThreshold(Double v) { this.lightWarnThreshold = v; }
    public Double getLightCritThreshold() { return lightCritThreshold; }
    public void setLightCritThreshold(Double v) { this.lightCritThreshold = v; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime v) { this.createTime = v; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime v) { this.updateTime = v; }
}
