package cn.mengw21.mylife.module.exportdata.archive;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.ArchiveLimits;
import cn.mengw21.mylife.module.knowledge.category.vo.KnowledgeCategoryVO;
import cn.mengw21.mylife.module.diary.service.DiaryService;
import cn.mengw21.mylife.module.event.service.ImportantEventService;
import cn.mengw21.mylife.module.knowledge.category.service.KnowledgeCategoryService;
import cn.mengw21.mylife.module.knowledge.note.service.KnowledgeNoteService;
import cn.mengw21.mylife.module.media.service.MediaService;
import cn.mengw21.mylife.module.media.vo.MediaVO;
import cn.mengw21.mylife.module.monthprofile.service.MonthProfileService;
import cn.mengw21.mylife.module.stage.service.LifeStageService;
import cn.mengw21.mylife.module.study.service.StudyRecordService;
import cn.mengw21.mylife.module.yearprofile.service.YearProfileService;
import cn.mengw21.mylife.security.CurrentUser;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
@RequiredArgsConstructor
public class AccountArchiveService {

    private static final int PAGE_SIZE = 100;

    private final ObjectMapper json;
    private final DiaryService diaries;
    private final StudyRecordService studies;
    private final ImportantEventService events;
    private final YearProfileService years;
    private final MonthProfileService months;
    private final LifeStageService stages;
    private final KnowledgeCategoryService categories;
    private final KnowledgeNoteService notes;
    private final MediaService media;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, rollbackFor = Exception.class)
    public Path createAccountArchive() throws IOException {
        if (CurrentUser.getTrialTemplateUserId() != null) {
            throw new BusinessException(ApiResponse.FORBIDDEN, "体验账号不能下载完整资料");
        }

        // 整包共享 InnoDB 只读一致性快照，不在读取原图时持有账号写锁。
        // 私有原图只新增、不覆盖；并发移除会使读取失败，禁止交付半包或跳过缺失文件。
        CurrentUser.requireUserId();
        var photos = new ArrayList<MediaVO>();
        readPages(page -> media.page(page, PAGE_SIZE, null), photos::add);
        if (photos.stream().anyMatch(row -> row.sizeBytes() <= 0 || row.sizeBytes() > ArchiveLimits.MAX_PHOTO_BYTES)
            || photos.stream().mapToLong(MediaVO::sizeBytes).sum() > ArchiveLimits.MAX_ALL_PHOTO_BYTES) {
            throw archiveLimitExceeded();
        }

        Path file = Files.createTempFile("mylife-account-archive-", ".zip");
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    try {
                        Files.deleteIfExists(file);
                    } catch (IOException exception) {
                        throw new IllegalStateException("无法清理未完成的导出资料", exception);
                    }
                }
            }
        });
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            var checksums = new HashMap<Long, String>();
            for (MediaVO photo : photos) {
                checksums.put(photo.id(), writePhoto(zip, photo));
            }
            writeRecords(zip, photos, checksums);
        }
        return file;
    }

    private void writeRecords(ZipOutputStream zip, List<MediaVO> photos, Map<Long, String> checksums) throws IOException {
        zip.putNextEntry(new ZipEntry("records.json"));
        try (JsonGenerator out = json.getFactory().createGenerator(new BoundedOutput(zip, ArchiveLimits.MAX_MANIFEST_BYTES))) {
            out.disable(JsonGenerator.Feature.AUTO_CLOSE_TARGET);
            out.writeStartObject();
            out.writeNumberField("schemaVersion", 2);
            out.writeStringField("exportedAt", Instant.now().toString());
            writeRecordPages(out, "diaries",
                page -> diaries.page(page, PAGE_SIZE, null, null, null, null), ArchiveRowMapping::diary);
            writeRecordPages(out, "studyRecords",
                page -> studies.page(page, PAGE_SIZE, null, null, null, null, null), ArchiveRowMapping::studyRecord);
            writeRecordPages(out, "events",
                page -> events.page(page, PAGE_SIZE, null, null, null), ArchiveRowMapping::importantEvent);
            writeRecordPages(out, "knowledgeNotes",
                page -> notes.page(page, PAGE_SIZE, null, null), ArchiveRowMapping::knowledgeNote);
            out.writeObjectField("yearProfiles",
                checkedRows(years.list()).stream().map(ArchiveRowMapping::yearProfile).toList());
            out.writeObjectField("monthProfiles",
                checkedRows(months.listOwnedNonEmptyProfiles()).stream().map(ArchiveRowMapping::monthProfile).toList());
            out.writeObjectField("lifeStages",
                checkedRows(stages.listWithMediaLinks()).stream().map(ArchiveRowMapping::lifeStage).toList());
            var tree = categories.tree();
            checkCategoryCount(tree, 0);
            out.writeObjectField("knowledgeCategories",
                tree.stream().map(ArchiveRowMapping::knowledgeCategory).toList());
            out.writeArrayFieldStart("photos");
            for (MediaVO photo : photos) {
                out.writeStartObject();
                out.writeStringField("path", photoPath(photo));
                out.writeStringField("sha256", checksums.get(photo.id()));
                out.writeObjectField("metadata", ArchiveRowMapping.media(photo));
                out.writeEndObject();
            }
            out.writeEndArray();
            out.writeEndObject();
        }
        zip.closeEntry();
    }

    static <T> List<T> checkedRows(List<T> rows) {
        if (rows.size() > ArchiveLimits.MAX_RECORDS) {
            throw archiveLimitExceeded();
        }
        return rows;
    }

    static int checkCategoryCount(List<KnowledgeCategoryVO> rows, int seen) {
        if (rows == null) {
            return seen;
        }
        int total = seen + rows.size();
        if (total > ArchiveLimits.MAX_RECORDS) {
            throw archiveLimitExceeded();
        }
        for (var row : rows) {
            total = checkCategoryCount(row.children(), total);
        }
        return total;
    }

    private <T> void writeRecordPages(
        JsonGenerator out,
        String field,
        LongFunction<PageResponse<T>> load,
        Function<T, ?> snapshot
    ) throws IOException {
        out.writeArrayFieldStart(field);
        readPages(load, row -> out.writeObject(snapshot.apply(row)));
        out.writeEndArray();
    }

    private <T> void readPages(LongFunction<? extends PageResponse<? extends T>> load, RecordConsumer<T> consumer)
        throws IOException {
        var first = load.apply(1);
        if (first.total() > ArchiveLimits.MAX_RECORDS) {
            throw archiveLimitExceeded();
        }
        for (T row : first.records()) {
            consumer.accept(row);
        }
        for (long page = 2; page <= first.pages(); page++) {
            for (T row : load.apply(page).records()) {
                consumer.accept(row);
            }
        }
    }

    private String writePhoto(ZipOutputStream zip, MediaVO photo) throws IOException {
        var content = media.getContent(photo.id());
        zip.putNextEntry(new ZipEntry(photoPath(photo)));
        String checksum;
        try (var source = content.resource().getInputStream()) {
            checksum = copyVerifiedPhoto(source, zip, photo.sizeBytes(), content.storedSha256());
        }
        zip.closeEntry();
        return checksum;
    }

    /** 原图与登记信息不符属于数据冲突，不等同于资料包超限或底层读写异常。 */
    static String copyVerifiedPhoto(
        InputStream source,
        OutputStream destination,
        long expectedSize,
        String expectedChecksum
    ) throws IOException {
        if (expectedChecksum == null || expectedChecksum.isBlank()) {
            throw new BusinessException(ApiResponse.CONFLICT, "原图缺少上传时的校验值，已停止导出");
        }
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
        byte[] buffer = new byte[(int) Math.min(expectedSize + 1, 64 * 1024)];
        long remaining = expectedSize;
        for (int read; (read = source.read(buffer)) != -1;) {
            if (read > remaining) {
                throw photoSizeConflict();
            }
            remaining -= read;
            digest.update(buffer, 0, read);
            destination.write(buffer, 0, read);
        }
        if (remaining != 0) {
            throw photoSizeConflict();
        }
        String actual = HexFormat.of().formatHex(digest.digest());
        if (!actual.equalsIgnoreCase(expectedChecksum)) {
            throw new BusinessException(ApiResponse.CONFLICT, "原图与上传时的校验值不一致，已停止导出");
        }
        return actual;
    }

    private static BusinessException photoSizeConflict() {
        return new BusinessException(ApiResponse.CONFLICT, "原图长度与上传记录不一致，已停止导出");
    }

    private static String photoPath(MediaVO photo) {
        String extension = switch (photo.mimeType()) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            default -> throw new BusinessException(ApiResponse.CONFLICT, "原图格式不受资料包支持，已停止导出");
        };
        return "photos/" + photo.id() + extension;
    }

    private static BusinessException archiveLimitExceeded() {
        return new BusinessException(ApiResponse.PAYLOAD_TOO_LARGE, "资料超过完整导出上限，请联系管理员");
    }

    private interface RecordConsumer<T> {
        void accept(T row) throws IOException;
    }

    private static class BoundedOutput extends FilterOutputStream {

        private long remaining;

        BoundedOutput(OutputStream out, long remaining) {
            super(out);
            this.remaining = remaining;
        }

        @Override
        public void write(int value) throws IOException {
            reserve(1);
            out.write(value);
        }

        @Override
        public void write(byte[] value, int offset, int length) throws IOException {
            reserve(length);
            out.write(value, offset, length);
        }

        private void reserve(int size) {
            if (size > remaining) {
                throw archiveLimitExceeded();
            }
            remaining -= size;
        }
    }
}
