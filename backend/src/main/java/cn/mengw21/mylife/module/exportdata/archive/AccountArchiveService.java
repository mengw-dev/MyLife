package cn.mengw21.mylife.module.exportdata.archive;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.ArchiveLimits;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.LongFunction;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
@RequiredArgsConstructor
public class AccountArchiveService {

    private static final int PAGE_SIZE = 100;

    private final AccountWriteLock accountWriteLock;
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

    @Transactional(rollbackFor = Exception.class)
    public Path createAccountArchive() throws IOException {
        if (CurrentUser.getTrialTemplateUserId() != null) {
            throw new BusinessException(ApiResponse.FORBIDDEN, "体验账号不能下载完整资料");
        }

        // 持有账号行锁直到归档完成，避免照片被删除，或关系与原图来自不同的写入时点。
        accountWriteLock.lockCurrentUser();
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
            writeRecordPages(out, "diaries", page -> diaries.page(page, PAGE_SIZE, null, null, null, null));
            writeRecordPages(out, "studyRecords", page -> studies.page(page, PAGE_SIZE, null, null, null, null, null));
            writeRecordPages(out, "events", page -> events.page(page, PAGE_SIZE, null, null, null));
            writeRecordPages(out, "knowledgeNotes", page -> notes.page(page, PAGE_SIZE, null, null));
            out.writeObjectField("yearProfiles", checkedRows(years.list()));
            out.writeObjectField("monthProfiles", checkedRows(months.listOwnedNonEmptyProfiles()));
            out.writeObjectField("lifeStages", checkedRows(stages.listWithMediaLinks()));
            var tree = categories.tree();
            checkCategoryCount(tree, 0);
            out.writeObjectField("knowledgeCategories", tree);
            out.writeArrayFieldStart("photos");
            for (MediaVO photo : photos) {
                out.writeStartObject();
                out.writeStringField("path", photoPath(photo));
                out.writeStringField("sha256", checksums.get(photo.id()));
                out.writeObjectField("metadata", photo);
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

    private void writeRecordPages(
        JsonGenerator out,
        String field,
        LongFunction<? extends PageResponse<?>> load
    ) throws IOException {
        out.writeArrayFieldStart(field);
        readPages(load, out::writeObject);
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
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
        zip.putNextEntry(new ZipEntry(photoPath(photo)));
        try (var source = content.resource().getInputStream()) {
            long size = source.transferTo(new DigestOutputStream(new BoundedOutput(zip, photo.sizeBytes()), digest));
            if (size != photo.sizeBytes()) {
                throw new IOException("照片长度与元数据不符");
            }
        }
        zip.closeEntry();
        String actual = HexFormat.of().formatHex(digest.digest());
        if (!actual.equalsIgnoreCase(content.storedSha256())) {
            throw new BusinessException(ApiResponse.CONFLICT, "原图与上传时的校验值不一致，已停止导出");
        }
        return actual;
    }

    private static String photoPath(MediaVO photo) {
        String extension = switch (photo.mimeType()) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            default -> ".bin";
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
