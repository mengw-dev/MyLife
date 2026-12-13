package cn.mengw21.mylife.module.media.mapper;

import cn.mengw21.mylife.module.media.entity.MediaFile;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MediaFileMapper extends BaseMapper<MediaFile> {
    @Select("SELECT COALESCE(SUM(size_bytes), 0) FROM media_file WHERE user_id = #{userId}")
    long sumOwnedMediaBytes(long userId);

    /** 活跃云草稿保留上传照片。JSON_TABLE 同时兼容已存的数字和字符串 ID。 */
    @Select("""
        SELECT EXISTS (
            SELECT 1
            FROM diary_cloud_draft d
            JOIN JSON_TABLE(d.payload, '$.mediaIds[*]' COLUMNS (media_id BIGINT PATH '$')) photo
            WHERE d.user_id = #{userId} AND d.payload IS NOT NULL AND photo.media_id = #{mediaId}
        ) OR EXISTS (
            SELECT 1
            FROM knowledge_note_cloud_draft d
            JOIN JSON_TABLE(d.payload, '$.mediaIds[*]' COLUMNS (media_id BIGINT PATH '$')) photo
            WHERE d.user_id = #{userId} AND d.payload IS NOT NULL AND photo.media_id = #{mediaId}
        )
        """)
    boolean hasCloudDraftReference(@Param("userId") long userId, @Param("mediaId") long mediaId);

    IPage<MediaFile> selectTrialAlbumPage(
        Page<MediaFile> page,
        @Param("userId") long userId,
        @Param("templateUserId") long templateUserId,
        @Param("keyword") String keyword
    );

    MediaFile selectTrialAlbumMedia(
        @Param("userId") long userId,
        @Param("templateUserId") long templateUserId,
        @Param("mediaId") long mediaId
    );
}
