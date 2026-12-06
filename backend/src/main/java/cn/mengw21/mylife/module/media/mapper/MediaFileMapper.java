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
