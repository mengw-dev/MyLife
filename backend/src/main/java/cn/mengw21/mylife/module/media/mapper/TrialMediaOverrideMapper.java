package cn.mengw21.mylife.module.media.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

@Mapper
public interface TrialMediaOverrideMapper {

    @Insert("""
        INSERT INTO trial_media_override (
            trial_user_id, template_media_id, description, taken_date, taken_date_overridden
        )
        VALUES (#{userId}, #{mediaId}, #{description}, #{takenDate}, #{takenDateSpecified})
        ON DUPLICATE KEY UPDATE
            description = #{description},
            taken_date = IF(#{takenDateSpecified}, #{takenDate}, taken_date),
            taken_date_overridden = taken_date_overridden OR #{takenDateSpecified}
        """)
    void saveTrialMediaMetadata(
        @Param("userId") long userId,
        @Param("mediaId") long mediaId,
        @Param("description") String description,
        @Param("takenDate") LocalDate takenDate,
        @Param("takenDateSpecified") boolean takenDateSpecified
    );

    @Insert("""
        INSERT INTO trial_media_override (trial_user_id, template_media_id, hidden)
        VALUES (#{userId}, #{mediaId}, TRUE)
        ON DUPLICATE KEY UPDATE hidden = TRUE, description = NULL, taken_date = NULL, taken_date_overridden = FALSE
        """)
    void hideTrialMedia(@Param("userId") long userId, @Param("mediaId") long mediaId);
}
