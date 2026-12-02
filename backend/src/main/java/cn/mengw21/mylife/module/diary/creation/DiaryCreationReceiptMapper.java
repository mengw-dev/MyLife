package cn.mengw21.mylife.module.diary.creation;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DiaryCreationReceiptMapper {

    @Select("""
        SELECT request_hash, diary_id
        FROM diary_creation_receipt
        WHERE user_id = #{userId} AND request_key = #{requestKey}
        """)
    DiaryCreationReceipt findReceipt(@Param("userId") long userId, @Param("requestKey") String requestKey);

    @Insert("""
        INSERT INTO diary_creation_receipt (user_id, request_key, request_hash, diary_id)
        VALUES (#{userId}, #{requestKey}, #{requestHash}, #{diaryId})
        """)
    void insertReceipt(
        @Param("userId") long userId,
        @Param("requestKey") String requestKey,
        @Param("requestHash") String requestHash,
        @Param("diaryId") long diaryId
    );
}
