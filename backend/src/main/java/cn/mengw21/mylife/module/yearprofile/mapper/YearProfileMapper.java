package cn.mengw21.mylife.module.yearprofile.mapper;

import cn.mengw21.mylife.module.yearprofile.entity.YearProfile;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface YearProfileMapper extends BaseMapper<YearProfile> {
    @Insert("""
        INSERT INTO year_profile(user_id, year, title, summary, cover_media_id, created_at, updated_at)
        VALUES(#{p.userId}, #{p.year}, #{p.title}, #{p.summary}, #{p.coverMediaId}, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
        ON DUPLICATE KEY UPDATE title = #{p.title}, summary = #{p.summary},
            cover_media_id = #{p.coverMediaId}, updated_at = UTC_TIMESTAMP(3)
        """)
    void upsert(@Param("p") YearProfile profile);

    // 内置模板启动补录只填缺失年份，保留库里已有的年度资料。
    @Insert("""
        INSERT INTO year_profile (user_id, year, title, summary, created_at, updated_at)
        VALUES (#{profile.userId}, #{profile.year}, #{profile.title}, #{profile.summary}, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
        ON DUPLICATE KEY UPDATE id = year_profile.id
        """)
    void insertYearProfileIfMissing(@Param("profile") YearProfile profile);

    // 只投影同一内置模板的年度文字，避免借用普通模板的私人资料或媒体 ID。
    @Select("""
        SELECT profile.year, profile.title, profile.summary
        FROM year_profile AS profile
        JOIN t_user AS template ON template.id = profile.user_id
        WHERE profile.user_id = #{templateUserId}
            AND template.trial_template_key = 'college-life'
            AND template.status = 1
            AND profile.year BETWEEN #{fromYear} AND #{toYear}
        ORDER BY profile.year DESC
        """)
    List<YearProfile> selectTemplateYearProfiles(
        @Param("templateUserId") long templateUserId,
        @Param("fromYear") int fromYear,
        @Param("toYear") int toYear
    );
}
