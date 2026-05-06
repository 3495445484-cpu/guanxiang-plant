-- 传感器数据表
CREATE TABLE sensor_data (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    device_id VARCHAR(64) NOT NULL COMMENT '设备ID',
    soil_moisture DECIMAL(5,2) COMMENT '土壤水分 %',
    soil_ph DECIMAL(4,2) COMMENT 'pH值',
    nitrogen DECIMAL(8,2) COMMENT '氮 mg/kg',
    phosphorus DECIMAL(8,2) COMMENT '磷 mg/kg',
    potassium DECIMAL(8,2) COMMENT '钾 mg/kg',
    recorded_at DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间',
    INDEX idx_device_id (device_id),
    INDEX idx_recorded_at (recorded_at)
) COMMENT '传感器数据表';
