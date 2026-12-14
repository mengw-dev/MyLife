package cn.mengw21.mylife.module.yearbook;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface YearbookMapper {
    CoverVO selectCover(@Param("userId") long userId);

    void saveCover(@Param("userId") long userId, @Param("cover") CoverSaveRequest cover);

    List<LocalDate> selectMemoryDates(
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("types") List<String> types,
        @Param("today") LocalDate today,
        @Param("random") boolean random,
        @Param("previous") LocalDate previous
    );

    LocalDate selectVisibleDate(
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("type") String type,
        @Param("recordId") long recordId
    );

    List<YearbookEntryVO> selectBookmarks(
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("types") List<String> types
    );

    List<YearbookEntryVO> selectPhotoEntries(
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("types") List<String> types,
        @Param("mediaId") long mediaId
    );

    void insertBookmark(@Param("userId") long userId, @Param("type") String type, @Param("recordId") long recordId);

    void deleteBookmark(@Param("userId") long userId, @Param("type") String type, @Param("recordId") long recordId);

    List<AfterthoughtVO> selectAfterthoughts(@Param("userId") long userId, @Param("diaryId") long diaryId);

    void insertAfterthought(
        @Param("userId") long userId,
        @Param("diaryId") long diaryId,
        @Param("key") String key,
        @Param("writtenOn") LocalDate writtenOn,
        @Param("content") String content
    );

    boolean matchesAfterthought(
        @Param("userId") long userId,
        @Param("diaryId") long diaryId,
        @Param("key") String key,
        @Param("content") String content
    );

    int deleteAfterthought(@Param("userId") long userId, @Param("diaryId") long diaryId, @Param("id") long id);
}
