package cn.mengw21.mylife.module.trial.mapper;

import cn.mengw21.mylife.module.trial.service.record.TrialRecordFilter;
import cn.mengw21.mylife.module.trial.service.record.TrialRecordReference;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

@Mapper
public interface TrialRecordMapper {

    IPage<TrialRecordReference> selectVisiblePage(
        IPage<TrialRecordReference> page,
        @Param("type") String type,
        @Param("userId") long userId,
        @Param("templateUserId") long templateUserId,
        @Param("filter") TrialRecordFilter filter
    );

    TrialRecordReference selectVisibleRecord(
        @Param("type") String type,
        @Param("userId") long userId,
        @Param("templateUserId") long templateUserId,
        @Param("visibleId") long visibleId
    );

    @Insert("""
        INSERT INTO trial_record_override (trial_user_id, record_type, template_record_id, copied_record_id)
        VALUES (#{userId}, #{type}, #{templateRecordId}, #{copiedRecordId})
        """)
    void insertPrivateCopy(
        @Param("userId") long userId,
        @Param("type") String type,
        @Param("templateRecordId") long templateRecordId,
        @Param("copiedRecordId") long copiedRecordId
    );

    @Insert("""
        INSERT INTO trial_record_override (trial_user_id, record_type, template_record_id, copied_record_id)
        VALUES (#{userId}, #{type}, #{templateRecordId}, NULL)
        ON DUPLICATE KEY UPDATE copied_record_id = NULL
        """)
    void hideTemplateRecord(
        @Param("userId") long userId,
        @Param("type") String type,
        @Param("templateRecordId") long templateRecordId
    );

    @Select("""
        <script>
        SELECT copied_record_id, template_record_id
        FROM trial_record_override
        WHERE trial_user_id = #{userId}
          AND record_type = #{type}
          AND copied_record_id IN
          <foreach collection="copyIds" item="id" open="(" separator="," close=")">#{id}</foreach>
        </script>
        """)
    List<CopyMapping> selectCopyMappings(
        @Param("type") String type,
        @Param("userId") long userId,
        @Param("copyIds") Collection<Long> copyIds
    );

    record CopyMapping(
        Long copiedRecordId,
        Long templateRecordId
    ) {
    }
}
