package com.contest.guanxiangplant.service.impl;

import lombok.extern.slf4j.Slf4j;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.contest.guanxiangplant.entity.Park;
import com.contest.guanxiangplant.mapper.ParkMapper;
import com.contest.guanxiangplant.service.ParkService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PostConstruct;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

@Slf4j
@Service
public class ParkServiceImpl implements ParkService {

    @Autowired
    private ParkMapper parkMapper;

    @Autowired
    private DataSource dataSource;

    /**
     * 启动时自动迁移 sensor_data 表：
     * 1. 表不存在则创建（含 park_id 列）
     * 2. 表存在但无 park_id 列则添加
     * 3. 回填已有记录的 park_id
     * 幂等：可重复执行，每次只做必要操作
     */
    @PostConstruct
    public void migrateSensorDataParkId() {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {

            // 检查表是否存在
            ResultSet rs = stmt.executeQuery(
                "SELECT COUNT(*) FROM information_schema.tables " +
                "WHERE table_schema = DATABASE() AND table_name = 'sensor_data'");
            rs.next();
            boolean tableExists = rs.getInt(1) > 0;
            rs.close();

            if (!tableExists) {
                // 表不存在，直接创建（含 park_id）
                stmt.execute(
                    "CREATE TABLE sensor_data (" +
                    "  id BIGINT PRIMARY KEY AUTO_INCREMENT," +
                    "  device_id VARCHAR(64) NOT NULL COMMENT '设备ID'," +
                    "  park_id BIGINT NOT NULL DEFAULT 1 COMMENT '所属园区ID'," +
                    "  soil_moisture DECIMAL(5,2) COMMENT '土壤水分 %'," +
                    "  soil_ph DECIMAL(4,2) COMMENT 'pH值'," +
                    "  nitrogen DECIMAL(8,2) COMMENT '氮 mg/kg'," +
                    "  phosphorus DECIMAL(8,2) COMMENT '磷 mg/kg'," +
                    "  potassium DECIMAL(8,2) COMMENT '钾 mg/kg'," +
                    "  recorded_at DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间'," +
                    "  INDEX idx_device_id (device_id)," +
                    "  INDEX idx_park_id (park_id)," +
                    "  INDEX idx_recorded_at (recorded_at)" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='传感器数据表'");

                // 插入各园区的初始示例数据
                stmt.execute("INSERT INTO sensor_data (device_id, park_id, soil_moisture, soil_ph, nitrogen, phosphorus, potassium) VALUES ('park_1', 1, 45.5, 6.5, 35.2, 18.1, 28.3)");
                stmt.execute("INSERT INTO sensor_data (device_id, park_id, soil_moisture, soil_ph, nitrogen, phosphorus, potassium) VALUES ('park_5', 5, 42.0, 6.3, 30.5, 15.8, 24.6)");
                stmt.execute("INSERT INTO sensor_data (device_id, park_id, soil_moisture, soil_ph, nitrogen, phosphorus, potassium) VALUES ('park_6', 6, 50.0, 6.8, 40.1, 20.3, 32.0)");

                return;
            }

            // 表存在，检查 park_id 列
            rs = stmt.executeQuery(
                "SELECT COUNT(*) FROM information_schema.columns " +
                "WHERE table_schema = DATABASE() AND table_name = 'sensor_data' AND column_name = 'park_id'");
            rs.next();
            boolean hasParkId = rs.getInt(1) > 0;
            rs.close();

            if (!hasParkId) {
                stmt.execute("ALTER TABLE sensor_data ADD COLUMN park_id BIGINT NOT NULL DEFAULT 1 COMMENT '所属园区ID'");
                stmt.execute("ALTER TABLE sensor_data ADD INDEX idx_park_id (park_id)");

                // 回填 park_id
                stmt.execute("UPDATE sensor_data SET park_id = 1 WHERE device_id IN ('park_1','device001','01','1') OR device_id LIKE '%/1' OR device_id REGEXP '(^|_)(1)$'");
                stmt.execute("UPDATE sensor_data SET park_id = 5 WHERE device_id IN ('park_5','device005','05','5')");
                stmt.execute("UPDATE sensor_data SET park_id = 6 WHERE device_id IN ('park_6','device006','06','6')");

            } else {

            }
        } catch (Exception e) {
            log.warn("[迁移警告] sensor_data 表迁移异常: {}", e.getMessage());
        }
    }

    @Override
    public List<Park> getByUserId(Long userId) {
        QueryWrapper<Park> q = new QueryWrapper<>();
        q.eq("user_id", userId);
        q.orderByAsc("id");  // 升序：新增园区排末尾
        return parkMapper.selectList(q);
    }

    @Override
    public List<Park> getAll() {
        QueryWrapper<Park> q = new QueryWrapper<>();
        q.orderByAsc("id");  // 升序：新增园区排末尾
        return parkMapper.selectList(q);
    }

    @Override
    public Park getByName(String name, Long userId) {
        QueryWrapper<Park> q = new QueryWrapper<>();
        q.eq("name", name).eq("user_id", userId);
        return parkMapper.selectOne(q);
    }

    @Override
    public Park getById(Long id) {
        return parkMapper.selectById(id);
    }

    @Override
    public Park add(Park park) {
        parkMapper.insert(park);
        return park;
    }

    @Override
    public Park update(Park park) {
        parkMapper.updateById(park);
        return parkMapper.selectById(park.getId());
    }

    @Override
    public void delete(Long id) {
        deleteRelatedData(List.of(id));
        parkMapper.deleteById(id);
    }

    @Override
    @Transactional
    public void batchDelete(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return;
        deleteRelatedData(ids);
        for (Long id : ids) {
            parkMapper.deleteById(id);
        }
    }

    /**
     * 删除所有关联数据（sensor_data / park_alarm_config / park_device_status / park_env_data）
     */
    private void deleteRelatedData(List<Long> parkIds) {
        if (parkIds == null || parkIds.isEmpty()) return;
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            // 构造 IN (id1, id2, ...) SQL 片段
            String idsStr = parkIds.toString().replace("[", "(").replace("]", ")");
            // 按依赖顺序删除：sensor_data → park_alarm_config → park_device_status → park_env_data
            stmt.executeUpdate("DELETE FROM sensor_data WHERE park_id IN " + idsStr);
            stmt.executeUpdate("DELETE FROM park_alarm_config WHERE park_id IN " + idsStr);
            stmt.executeUpdate("DELETE FROM park_device_status WHERE park_id IN " + idsStr);
            stmt.executeUpdate("DELETE FROM park_env_data WHERE park_id IN " + idsStr);
        } catch (Exception e) {
            throw new RuntimeException("删除园区关联数据失败: " + e.getMessage(), e);
        }
    }
}
