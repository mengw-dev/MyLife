package cn.mengw21.mylife.module.record.creation;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RecordCreationReceiptMapper {

    @Select("""
        SELECT request_hash, COALESCE(study_id, event_id) AS record_id
        FROM record_creation_receipt
        WHERE user_id = #{userId} AND record_type = #{type} AND request_key = #{key}
        """)
    RecordCreationReceipt findReceipt(
        @Param("userId") long userId,
        @Param("type") String type,
        @Param("key") String key
    );

    @Insert("""
        INSERT INTO record_creation_receipt (user_id, record_type, request_key, request_hash, study_id, event_id)
        VALUES (#{userId}, #{type}, #{key}, #{hash}, #{studyId}, #{eventId})
        """)
    void insertReceipt(
        @Param("userId") long userId,
        @Param("type") String type,
        @Param("key") String key,
        @Param("hash") String hash,
        @Param("studyId") Long studyId,
        @Param("eventId") Long eventId
    );
}
