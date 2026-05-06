package com.contest.guanxiangplant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("chat_record")
public class ChatRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户ID */
    private Long userId;

    /** 园区ID（可选） */
    private Long parkId;

    /** 用户提问 */
    private String question;

    /** AI 回复 */
    private String answer;

    /** 创建时间 */
    private LocalDateTime createTime;
}
