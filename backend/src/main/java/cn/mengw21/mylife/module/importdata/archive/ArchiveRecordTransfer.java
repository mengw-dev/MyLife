package cn.mengw21.mylife.module.importdata.archive;

import cn.mengw21.mylife.common.util.ArchiveLimits;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.diary.dto.DiarySaveRequest;
import cn.mengw21.mylife.module.diary.service.DiaryService;
import cn.mengw21.mylife.module.event.dto.ImportantEventSaveRequest;
import cn.mengw21.mylife.module.event.service.ImportantEventService;
import cn.mengw21.mylife.module.knowledge.category.dto.KnowledgeCategorySaveRequest;
import cn.mengw21.mylife.module.knowledge.category.service.KnowledgeCategoryService;
import cn.mengw21.mylife.module.knowledge.category.vo.KnowledgeCategoryVO;
import cn.mengw21.mylife.module.knowledge.note.dto.KnowledgeNoteSaveRequest;
import cn.mengw21.mylife.module.knowledge.note.service.KnowledgeNoteService;
import cn.mengw21.mylife.module.media.service.MediaService;
import cn.mengw21.mylife.module.media.service.upload.MediaUploadValidator;
import cn.mengw21.mylife.module.monthprofile.dto.MonthProfileSaveRequest;
import cn.mengw21.mylife.module.monthprofile.service.MonthProfileService;
import cn.mengw21.mylife.module.monthprofile.vo.MonthProfileVO;
import cn.mengw21.mylife.module.stage.dto.LifeStageMediaRequest;
import cn.mengw21.mylife.module.stage.dto.LifeStageSaveRequest;
import cn.mengw21.mylife.module.stage.service.LifeStageService;
import cn.mengw21.mylife.module.study.dto.StudyRecordSaveRequest;
import cn.mengw21.mylife.module.study.service.StudyRecordService;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.service.TimelineDailySummaryService;
import cn.mengw21.mylife.module.yearprofile.dto.YearProfileSaveRequest;
import cn.mengw21.mylife.module.yearprofile.highlight.YearHighlightSaveRequest;
import cn.mengw21.mylife.module.yearprofile.service.YearProfileService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.zip.ZipFile;

import static cn.mengw21.mylife.module.importdata.archive.ArchivePackageReader.invalid;

@Component
@RequiredArgsConstructor
class ArchiveRecordTransfer {

    private final ArchivePackageReader packages;
    private final MediaService media;
    private final MediaUploadValidator mediaValidator;
    private final LifeStageService stages;
    private final DiaryService diaries;
    private final ImportantEventService events;
    private final StudyRecordService studies;
    private final KnowledgeCategoryService categories;
    private final KnowledgeNoteService notes;
    private final YearProfileService years;
    private final MonthProfileService months;
    private final TimelineDailySummaryService summaries;
    private final JdbcTemplate jdbc;
    private final Validator validator;

    Map<String, Integer> transfer(ZipFile zip, ArchiveManifest archive, long userId, boolean apply, Set<String> skip)
        throws IOException {
        var photoIds = new IdMap("照片");
        var stageIds = new IdMap("人生阶段");
        var categoryIds = new IdMap("知识分类");
        var noteIds = new IdMap("知识笔记");
        var diaryIds = new IdMap("日记");
        var studyIds = new IdMap("学习记录");
        var eventIds = new IdMap("重要事件");

        for (var photo : ordered(archive.photos(), row -> row.metadata().id())) {
            var row = photo.metadata();
            RecordDates.validateRange(row.takenDate(), null);
            var file = new ArchivePhoto(row.originalName(), row.mimeType(), packages.readPhoto(zip, photo.path()));
            if (apply) {
                var created = media.upload(file, row.description(), row.takenDate());
                verifyPhotoType(row.mimeType(), created.mimeType());
                photoIds.add(row.id(), created.id());
                restoreTimes(Table.MEDIA, userId, created.id(), row.createdAt(), null);
            } else {
                var accepted = mediaValidator.validateUpload(file, row.description());
                verifyPhotoType(row.mimeType(), accepted.mimeType());
                photoIds.add(row.id(), row.id());
            }
        }
        for (var row : ordered(archive.lifeStages(), row -> row.id())) {
            RecordDates.validateRange(row.startDate(), row.endDate());
            var request = check(new LifeStageSaveRequest(row.name(), row.startDate(), row.endDate(), row.description(),
                photoIds.find(row.coverMediaId()), row.sortOrder()));
            var attachments = check(new LifeStageMediaRequest(photoIds.findAll(row.mediaIds())));
            long id = apply ? stages.create(request) : row.id();
            stageIds.add(row.id(), id);
            if (apply) {
                stages.replaceMediaLinks(id, attachments);
                restoreTimes(Table.STAGE, userId, id, row.createdAt(), row.updatedAt());
            }
        }
        transferCategories(archive.knowledgeCategories(), null, 1, categoryIds, apply);
        for (var row : ordered(archive.knowledgeNotes(), row -> row.id())) {
            var request = check(new KnowledgeNoteSaveRequest(row.title(), row.contentMarkdown(),
                categoryIds.find(row.categoryId()), photoIds.findAll(row.mediaIds()), null));
            long id = apply ? notes.create(request) : row.id();
            noteIds.add(row.id(), id);
            if (apply) restoreTimes(Table.NOTE, userId, id, row.createdAt(), row.updatedAt());
        }
        for (var row : ordered(archive.diaries(), row -> row.id())) {
            var request = check(new DiarySaveRequest(
                row.title(),
                row.content(),
                row.recordDate(),
                row.weatherCode(),
                stageIds.find(row.stageId()),
                photoIds.findAll(row.mediaIds()),
                null
            ));
            long id = apply ? diaries.create(request, null) : row.id();
            diaryIds.add(row.id(), id);
            if (apply) restoreTimes(Table.DIARY, userId, id, row.createdAt(), row.updatedAt());
        }
        for (var row : ordered(archive.studyRecords(), row -> row.id())) {
            var request = check(new StudyRecordSaveRequest(row.title(), row.content(), row.understanding(), row.questions(),
                row.studyDate(), noteIds.find(row.noteId()), stageIds.find(row.stageId()), null));
            if (row.noteTitleSnapshot() != null && row.noteTitleSnapshot().length() > 200) {
                throw invalid("学习记录中的关联笔记标题超过 200 字");
            }
            long id = apply ? studies.create(request, null) : row.id();
            studyIds.add(row.id(), id);
            if (apply) {
                restoreTimes(Table.STUDY, userId, id, row.createdAt(), row.updatedAt());
                jdbc.update("UPDATE study_record SET note_title_snapshot = ? WHERE user_id = ? AND id = ?",
                    row.noteTitleSnapshot(), userId, id);
            }
        }
        for (var row : ordered(archive.events(), row -> row.id())) {
            var request = check(new ImportantEventSaveRequest(row.title(), row.eventDate(), row.description(),
                stageIds.find(row.stageId()), diaryIds.find(row.diaryId()), photoIds.findAll(row.mediaIds()), null));
            long id = apply ? events.create(request, null) : row.id();
            eventIds.add(row.id(), id);
            if (apply) restoreTimes(Table.EVENT, userId, id, row.createdAt(), row.updatedAt());
        }
        transferProfiles(archive, userId, photoIds, diaryIds, eventIds, apply, skip);

        if (apply) {
            // 记录服务已更新计数，恢复历史创建时间后重新选出每日代表记录。
            archive.diaries().stream().map(row -> row.recordDate()).distinct()
                .forEach(date -> summaries.refreshDate(userId, EntryType.DIARY, date));
            archive.studyRecords().stream().map(row -> row.studyDate()).distinct()
                .forEach(date -> summaries.refreshDate(userId, EntryType.STUDY, date));
            archive.events().stream().map(row -> row.eventDate()).distinct()
                .forEach(date -> summaries.refreshDate(userId, EntryType.EVENT, date));
        }

        return Map.of("photos", photoIds.size(), "lifeStages", stageIds.size(), "knowledgeCategories", categoryIds.size(),
            "knowledgeNotes", noteIds.size(), "diaries", diaryIds.size(), "studyRecords", studyIds.size(),
            "events", eventIds.size(), "yearProfiles", archive.yearProfiles().size(),
            "monthProfiles", archive.monthProfiles().size());
    }

    private void transferCategories(List<KnowledgeCategoryVO> rows, Long parent, int depth, IdMap ids, boolean apply) {
        if (rows == null) return;
        if (!rows.isEmpty() && depth > 21) {
            throw invalid("知识分类超过 21 层");
        }
        for (var row : rows) {
            if (row == null || !Objects.equals(row.parentId(), parent)) {
                throw invalid("知识分类的父子关系无效");
            }
            requireId(row.id());
            var request = check(new KnowledgeCategorySaveRequest(row.name(), ids.find(parent), row.sortOrder()));
            ids.add(row.id(), apply ? categories.create(request) : row.id());
            if (ids.size() > ArchiveLimits.MAX_RECORDS) throw invalid("知识分类超过资料包数量上限");
            transferCategories(row.children(), row.id(), depth + 1, ids, apply);
        }
    }

    private void transferProfiles(
        ArchiveManifest archive, long userId, IdMap photoIds, IdMap diaryIds, IdMap eventIds,
        boolean apply, Set<String> skip
    ) {
        Set<String> periods = new HashSet<>();
        for (var row : archive.yearProfiles()) {
            validatePeriod(row.year(), null);
            String key = row.year().toString();
            if (!periods.add(key)) throw invalid("资料包含有重复的年度回顾");
            var highlights = row.highlights() == null ? null : row.highlights().stream().map(item -> {
                if (item == null || item.type() == null || item.id() == null) throw invalid("年度精选缺少记录标识");
                IdMap ids = switch (item.type()) {
                    case "diary" -> diaryIds;
                    case "event" -> eventIds;
                    case "photo" -> photoIds;
                    default -> throw invalid("年度精选的记录类型无效");
                };
                return new YearHighlightSaveRequest(item.type(), ids.find(item.id()));
            }).toList();
            var request = check(new YearProfileSaveRequest(
                row.title(), row.summary(), photoIds.find(row.coverMediaId()), null, highlights));
            if (highlights != null && new HashSet<>(highlights).size() != highlights.size()) {
                throw invalid("年度精选包含重复记录");
            }
            if (apply && !skip.contains(key)) {
                var result = years.upsert(row.year(), request);
                restoreTimes(Table.YEAR, userId, result.id(), row.createdAt(), row.updatedAt());
            }
        }
        for (var row : archive.monthProfiles()) {
            validatePeriod(row.year(), row.month());
            String key = monthKey(row);
            if (!periods.add(key)) throw invalid("资料包含有重复的月度回顾");
            var request = new MonthProfileSaveRequest();
            request.setTitle(row.title());
            request.setSummary(row.summary());
            request.setCoverMediaId(photoIds.find(row.coverMediaId()));
            check(request);
            if (apply && !skip.contains(key)) months.save(row.year(), row.month(), request);
        }
    }

    static String monthKey(MonthProfileVO row) {
        return "%04d-%02d".formatted(row.year(), row.month());
    }

    private void validatePeriod(Integer year, Integer month) {
        if (year == null || year < 1000 || year > 9999 || (month != null && (month < 1 || month > 12))) {
            throw invalid("回顾年月超出有效范围");
        }
    }

    private void verifyPhotoType(String declared, String actual) {
        if (!Objects.equals(declared, actual)) throw invalid("照片实际类型与资料清单不一致");
    }

    private <T> T check(T request) {
        var problems = validator.validate(request);
        if (!problems.isEmpty()) {
            throw invalid("资料包字段无效：" + problems.iterator().next().getMessage());
        }
        return request;
    }

    private void restoreTimes(Table table, long userId, long id, LocalDateTime created, LocalDateTime updated) {
        if (created == null && updated == null) return;
        if (table == Table.MEDIA) {
            jdbc.update("UPDATE media_file SET created_at = ? WHERE user_id = ? AND id = ?", created, userId, id);
            return;
        }
        jdbc.update("UPDATE " + table.nameInDatabase
            + " SET created_at = COALESCE(?, created_at), updated_at = COALESCE(?, updated_at) WHERE user_id = ? AND id = ?",
            created, updated, userId, id);
    }

    private enum Table {
        MEDIA("media_file"), DIARY("diary"), STUDY("study_record"), EVENT("important_event"),
        NOTE("knowledge_note"), YEAR("year_profile"), STAGE("life_stage");

        private final String nameInDatabase;

        Table(String nameInDatabase) {
            this.nameInDatabase = nameInDatabase;
        }
    }

    private static <T> List<T> ordered(List<T> rows, Function<T, Long> id) {
        for (T row : rows) requireId(id.apply(row));
        return rows.stream().sorted(Comparator.comparing(id)).toList();
    }

    private static void requireId(Long id) {
        if (id == null || id <= 0) throw invalid("资料包缺少有效的记录标识");
    }

    private record IdMap(String label, Map<Long, Long> ids) {
        IdMap(String label) {
            this(label, new HashMap<>());
        }

        void add(long sourceId, long targetId) {
            if (ids.putIfAbsent(sourceId, targetId) != null) throw invalid(label + "的记录标识重复");
        }

        Long find(Long sourceId) {
            if (sourceId == null) return null;
            Long targetId = ids.get(sourceId);
            if (targetId == null) throw invalid("资料包引用了缺失的" + label);
            return targetId;
        }

        List<Long> findAll(List<Long> sourceIds) {
            if (sourceIds == null) return List.of();
            if (sourceIds.stream().anyMatch(Objects::isNull) || new HashSet<>(sourceIds).size() != sourceIds.size()) {
                throw invalid("资料包中的" + label + "关联无效或重复");
            }
            return sourceIds.stream().map(this::find).toList();
        }

        int size() {
            return ids.size();
        }
    }

    private record ArchivePhoto(String filename, String mimeType, byte[] bytes) implements MultipartFile {
        @Override public String getName() { return "photo"; }
        @Override public String getOriginalFilename() { return filename; }
        @Override public String getContentType() { return mimeType; }
        @Override public boolean isEmpty() { return bytes.length == 0; }
        @Override public long getSize() { return bytes.length; }
        @Override public byte[] getBytes() { return bytes; }
        @Override public ByteArrayInputStream getInputStream() { return new ByteArrayInputStream(bytes); }
        @Override public void transferTo(File dest) throws IOException { Files.write(dest.toPath(), bytes); }
    }
}
