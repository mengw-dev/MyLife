package cn.mengw21.mylife.module.yearprofile.mapper;

import cn.mengw21.mylife.module.yearprofile.entity.YearProfile;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

/**
 * 年度资料 Mapper，CRUD 由 MyBatis-Plus BaseMapper 提供
 */
@Mapper
public interface YearProfileMapper extends BaseMapper<YearProfile> {
    @Insert("""
        INSERT INTO year_profile(user_id, year, title, summary, cover_media_id, created_at, updated_at)
        VALUES(#{p.userId}, #{p.year}, #{p.title}, #{p.summary}, #{p.coverMediaId}, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
        ON DUPLICATE KEY UPDATE title = #{p.title}, summary = #{p.summary},
            cover_media_id = #{p.coverMediaId}, updated_at = UTC_TIMESTAMP(3)
        """)
    void upsert(@Param("p") YearProfile profile);
}
