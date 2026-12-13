package cn.mengw21.mylife.module.archive;

import cn.mengw21.mylife.module.diary.DiaryWeather;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 持久资料包格式 1/2 的字段契约。页面类型可以独立演进；归档字段变更必须评估兼容性。 */
public final class ArchiveRows {
    private ArchiveRows() {
    }

    public record Diary(
        @JsonSerialize(using = ToStringSerializer.class)
        Long id,
        String title,
        String content,
        LocalDate recordDate,
        DiaryWeather weatherCode,
        @JsonSerialize(using = ToStringSerializer.class)
        Long stageId,
        @JsonSerialize(contentUsing = ToStringSerializer.class)
        List<Long> mediaIds,
        LocalDate illustrationId,
        long version,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
    ) {
    }

    public record ImportantEvent(
        @JsonSerialize(using = ToStringSerializer.class)
        Long id,
        Long version,
        String title,
        LocalDate eventDate,
        String description,
        @JsonSerialize(using = ToStringSerializer.class)
        Long stageId,
        @JsonSerialize(using = ToStringSerializer.class)
        Long diaryId,
        @JsonSerialize(contentUsing = ToStringSerializer.class)
        List<Long> mediaIds,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
    ) {
    }

    public record KnowledgeCategory(
        @JsonSerialize(using = ToStringSerializer.class)
        Long id,
        String name,
        @JsonSerialize(using = ToStringSerializer.class)
        Long parentId,
        Integer sortOrder,
        List<KnowledgeCategory> children
    ) {
    }

    public record KnowledgeNote(
        @JsonSerialize(using = ToStringSerializer.class)
        Long id,
        String title,
        String contentMarkdown,
        @JsonSerialize(using = ToStringSerializer.class)
        Long categoryId,
        @JsonSerialize(contentUsing = ToStringSerializer.class)
        List<Long> mediaIds,
        long version,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
    ) {
    }

    public record Media(
        @JsonSerialize(using = ToStringSerializer.class)
        Long id,
        String originalName,
        String mimeType,
        Long sizeBytes,
        String description,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        LocalDate takenDate,
        Integer width,
        Integer height,
        LocalDateTime createdAt,
        boolean templatePhoto
    ) {
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record MonthProfile(
        int year,
        int month,
        String title,
        String summary,
        @JsonSerialize(using = ToStringSerializer.class)
        Long coverMediaId,
        Long version
    ) {
    }

    public record LifeStage(
        @JsonSerialize(using = ToStringSerializer.class)
        Long id,
        String name,
        LocalDate startDate,
        LocalDate endDate,
        String description,
        @JsonSerialize(using = ToStringSerializer.class)
        Long coverMediaId,
        Integer sortOrder,
        @JsonSerialize(contentUsing = ToStringSerializer.class)
        List<Long> mediaIds,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
    ) {
    }

    public record StudyRecord(
        @JsonSerialize(using = ToStringSerializer.class)
        Long id,
        Long version,
        String title,
        String content,
        String understanding,
        String questions,
        LocalDate studyDate,
        @JsonSerialize(using = ToStringSerializer.class)
        Long noteId,
        String noteTitleSnapshot,
        @JsonSerialize(using = ToStringSerializer.class)
        Long stageId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
    ) {
    }

    public record YearProfile(
        @JsonSerialize(using = ToStringSerializer.class)
        Long id,
        Integer year,
        String title,
        String summary,
        @JsonSerialize(using = ToStringSerializer.class)
        Long coverMediaId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Long version,
        List<YearHighlight> highlights
    ) {
    }

    public record YearHighlight(
        String type,
        @JsonSerialize(using = ToStringSerializer.class)
        Long id,
        String title,
        LocalDate date
    ) {
    }
}
