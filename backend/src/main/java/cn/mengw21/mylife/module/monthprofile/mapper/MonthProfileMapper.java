package cn.mengw21.mylife.module.monthprofile.mapper;

import cn.mengw21.mylife.module.monthprofile.vo.MonthProfileVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MonthProfileMapper {

    @Select("""
        SELECT year, month, title, summary, cover_media_id
        FROM month_profile
        WHERE user_id = #{userId}
            AND year = #{year}
        """)
    List<MonthProfileVO> selectOwnedProfiles(@Param("userId") long userId, @Param("year") int year);

    @Select("""
        SELECT profile.year, profile.month, profile.title, profile.summary, NULL AS cover_media_id
        FROM month_profile AS profile
        JOIN t_user AS template ON template.id = profile.user_id
        WHERE profile.user_id = #{templateUserId}
            AND template.trial_template_key = 'college-life'
            AND template.status = 1
            AND profile.year = #{year}
        """)
    List<MonthProfileVO> selectTemplateProfiles(@Param("templateUserId") long templateUserId, @Param("year") int year);

    @Select("""
        SELECT year, month, title, summary, cover_media_id
        FROM month_profile
        WHERE user_id = #{userId}
            AND (title IS NOT NULL OR summary IS NOT NULL OR cover_media_id IS NOT NULL)
        ORDER BY year DESC, month DESC
        """)
    List<MonthProfileVO> selectOwnedNonEmptyProfiles(@Param("userId") long userId);

    @Insert("""
        INSERT INTO month_profile (user_id, year, month, title, summary, cover_media_id)
        VALUES (#{userId}, #{profile.year}, #{profile.month}, #{profile.title}, #{profile.summary}, #{profile.coverMediaId})
        ON DUPLICATE KEY UPDATE
            title = #{profile.title},
            summary = #{profile.summary},
            cover_media_id = #{profile.coverMediaId}
        """)
    void upsert(@Param("userId") long userId, @Param("profile") MonthProfileVO profile);

    @Insert("""
        INSERT INTO month_profile (user_id, year, month, title, summary)
        VALUES (#{userId}, #{profile.year}, #{profile.month}, #{profile.title}, #{profile.summary})
        ON DUPLICATE KEY UPDATE title = month_profile.title
        """)
    void insertIfMissing(@Param("userId") long userId, @Param("profile") MonthProfileVO profile);

    @Select("""
        SELECT EXISTS (
            SELECT 1 FROM month_profile WHERE cover_media_id = #{mediaId}
        )
        """)
    boolean hasCoverReference(@Param("mediaId") Long mediaId);

    @Delete("""
        DELETE FROM month_profile
        WHERE user_id = #{userId}
            AND year = #{year}
            AND month = #{month}
        """)
    void deleteOwnedProfile(@Param("userId") long userId, @Param("year") int year, @Param("month") int month);
}
