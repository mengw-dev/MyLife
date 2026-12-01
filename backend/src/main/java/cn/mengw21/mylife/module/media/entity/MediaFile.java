package cn.mengw21.mylife.module.media.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HexFormat;

/**
 * 记录上传文件或内置模板插图的元数据。
 */
@Data
@TableName("media_file")
public class MediaFile {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 服务端生成的文件存储标识（相对私有目录的路径） */
    private String storageKey;

    /** 内置模板插图在随应用发布的清单中的日期。 */
    private LocalDate templateIllustrationDate;

    private String originalName;

    /** 文件 MIME 类型 */
    private String mimeType;

    private Long sizeBytes;

    /** 文件 SHA-256 校验值 */
    private String sha256;

    /** 图片宽度（无法解析时为 null） */
    private Integer width;

    /** 图片高度（无法解析时为 null） */
    private Integer height;

    /** 照片描述 */
    private String description;

    private LocalDate takenDate;

    /** 上传时间，插入时自动填充（UTC） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 算法不可用", exception);
        }
    }
}
