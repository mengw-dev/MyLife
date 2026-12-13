package cn.mengw21.mylife.module.media.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface PendingMediaDeletionMapper {
    @Insert("""
        INSERT INTO pending_media_deletion (storage_key, next_attempt_at)
        VALUES (#{storageKey}, UTC_TIMESTAMP(3))
        """)
    void enqueue(String storageKey);

    @Insert("""
        INSERT INTO pending_media_deletion (storage_key, next_attempt_at)
        VALUES (#{storageKey}, UTC_TIMESTAMP(3) + INTERVAL 10 MINUTE)
        """)
    void reserveUpload(String storageKey);

    @Select("""
        SELECT storage_key FROM pending_media_deletion
        WHERE next_attempt_at <= UTC_TIMESTAMP(3)
        ORDER BY next_attempt_at, storage_key
        LIMIT 100
        """)
    List<String> listDueKeys();

    @Delete("DELETE FROM pending_media_deletion WHERE storage_key = #{storageKey}")
    int complete(String storageKey);

    @Select("""
        SELECT storage_key FROM pending_media_deletion
        WHERE storage_key = #{storageKey} AND next_attempt_at <= UTC_TIMESTAMP(3)
        FOR UPDATE SKIP LOCKED
        """)
    String lockDueKey(String storageKey);

    @Update("""
        UPDATE pending_media_deletion
        SET next_attempt_at = UTC_TIMESTAMP(3) + INTERVAL 5 MINUTE
        WHERE storage_key = #{storageKey}
        """)
    void defer(String storageKey);
}
