package cn.mengw21.mylife.module.media.mapper;

import cn.mengw21.mylife.module.media.entity.MediaFile;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MediaFileMapper extends BaseMapper<MediaFile> {
    @Select("SELECT COALESCE(SUM(size_bytes), 0) FROM media_file WHERE user_id = #{userId}")
    long sumOwnedMediaBytes(long userId);
}
