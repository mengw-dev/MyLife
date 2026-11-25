package cn.mengw21.mylife.common.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/** 共享主键和 UTC 审计时间。Lombok 子类应将基类字段纳入 equals 和 hashCode。 */
@Data
public abstract class BaseEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，数据库自增（BIGINT UNSIGNED）
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 创建时间，插入时由 MyMetaObjectHandler 自动填充（UTC）
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 更新时间，插入和更新时由 MyMetaObjectHandler 自动填充（UTC）
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
