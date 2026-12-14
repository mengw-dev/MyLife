package cn.mengw21.mylife.module.trash.mapper;

import cn.mengw21.mylife.module.trash.model.DeletedRecordReference;
import cn.mengw21.mylife.module.trash.model.DeletedRecordType;
import cn.mengw21.mylife.module.trash.vo.DeletedRecordVO;
import cn.mengw21.mylife.module.trash.vo.RestoreResultVO;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface DeletedRecordMapper {
    @Update("""
        UPDATE yearbook_bookmark SET deleted_id = #{archiveId}
        WHERE user_id = #{userId} AND record_type = #{type} AND record_id = #{recordId}
        """)
    void setBookmarkArchive(
        @Param("userId") long userId,
        @Param("type") String type,
        @Param("recordId") long recordId,
        @Param("archiveId") Long archiveId
    );

    @Update("""
        UPDATE diary_afterthought SET deleted_id = #{archiveId}
        WHERE user_id = #{userId} AND diary_id = #{recordId}
        """)
    void setAfterthoughtArchive(
        @Param("userId") long userId,
        @Param("recordId") long recordId,
        @Param("archiveId") Long archiveId
    );

    int archiveRecord(
        @Param("userId") long userId,
        @Param("type") DeletedRecordType type,
        @Param("recordId") long recordId
    );

    long findArchivedId(
        @Param("userId") long userId,
        @Param("type") DeletedRecordType type,
        @Param("recordId") long recordId
    );

    IPage<DeletedRecordVO> pageRecords(@Param("page") IPage<DeletedRecordVO> page, @Param("userId") long userId);

    DeletedRecordReference lockAvailableRecord(@Param("userId") long userId, @Param("id") long id);

    RestoreResultVO findRestoreChanges(@Param("userId") long userId, @Param("id") long id);

    int restoreRecord(
        @Param("userId") long userId,
        @Param("type") DeletedRecordType type,
        @Param("id") long id
    );

    void ensureRecoveryCategory(@Param("userId") long userId, @Param("id") long id);

    void archiveMediaLinks(
        @Param("id") long id,
        @Param("type") DeletedRecordType type,
        @Param("recordId") long recordId
    );

    void restoreMediaLinks(
        @Param("userId") long userId,
        @Param("id") long id,
        @Param("type") DeletedRecordType type,
        @Param("recordId") long recordId
    );

    List<Long> findRemainingMediaIds(@Param("userId") long userId, @Param("id") long id);

    void archiveDiaryReferences(
        @Param("userId") long userId,
        @Param("id") long id,
        @Param("recordId") long recordId
    );

    void restoreDiaryReferences(
        @Param("userId") long userId,
        @Param("id") long id,
        @Param("recordId") long recordId
    );

    void archiveNoteReferences(
        @Param("userId") long userId,
        @Param("id") long id,
        @Param("recordId") long recordId
    );

    void restoreNoteReferences(
        @Param("userId") long userId,
        @Param("id") long id,
        @Param("recordId") long recordId
    );

    void restoreCreationReceipt(
        @Param("userId") long userId,
        @Param("type") DeletedRecordType type,
        @Param("id") long id
    );

    void deleteArchive(@Param("userId") long userId, @Param("id") long id);

    void captureDeletedParent(@Param("userId") long userId, @Param("id") long id);

    void rememberRestoredChild(@Param("userId") long userId, @Param("id") long id);

    int purgeExpired();
}
