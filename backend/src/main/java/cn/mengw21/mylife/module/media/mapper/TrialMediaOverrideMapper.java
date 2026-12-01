package cn.mengw21.mylife.module.media.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TrialMediaOverrideMapper {

    @Insert("""
        INSERT INTO trial_media_override (trial_user_id, template_media_id, description)
        VALUES (#{userId}, #{mediaId}, #{description})
        ON DUPLICATE KEY UPDATE description = #{description}
        """)
    void saveTrialMediaDescription(
        @Param("userId") long userId,
        @Param("mediaId") long mediaId,
        @Param("description") String description
    );

    @Insert("""
        INSERT INTO trial_media_override (trial_user_id, template_media_id, hidden)
        VALUES (#{userId}, #{mediaId}, TRUE)
        ON DUPLICATE KEY UPDATE hidden = TRUE, description = NULL
        """)
    void hideTrialMedia(@Param("userId") long userId, @Param("mediaId") long mediaId);
}
