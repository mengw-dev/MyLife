package cn.mengw21.mylife.module.exportdata;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.diary.service.DiaryService;
import cn.mengw21.mylife.module.event.service.ImportantEventService;
import cn.mengw21.mylife.module.knowledge.category.service.KnowledgeCategoryService;
import cn.mengw21.mylife.module.knowledge.category.vo.KnowledgeCategoryVO;
import cn.mengw21.mylife.module.knowledge.note.service.KnowledgeNoteService;
import cn.mengw21.mylife.module.monthprofile.service.MonthProfileService;
import cn.mengw21.mylife.module.stage.service.LifeStageService;
import cn.mengw21.mylife.module.study.service.StudyRecordService;
import cn.mengw21.mylife.module.yearprofile.service.YearProfileService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.function.LongFunction;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class TextExportService {

    private static final int PAGE_SIZE = 20;
    private static final int MAX_BYTES = 16 * 1024 * 1024;
    private static final int MAX_RECORDS = 5000;

    private final ObjectMapper json;
    private final DiaryService diaries;
    private final StudyRecordService studies;
    private final ImportantEventService events;
    private final YearProfileService years;
    private final MonthProfileService months;
    private final KnowledgeNoteService notes;
    private final KnowledgeCategoryService categories;
    private final LifeStageService stages;

    @Transactional(readOnly = true)
    public byte[] exportRecords(TextExportRequest request) throws IOException {
        List<Long> categoryIds = resolveExportCategoryIds(request.categoryId());
        var output = new BoundedBuffer();
        if (request.format() == TextExportRequest.Format.JSON) {
            writeJson(output, request, categoryIds);
        } else {
            writeMarkdown(output, request, categoryIds);
        }
        return output.toByteArray();
    }

    private void writeJson(BoundedBuffer output, TextExportRequest request, List<Long> categoryIds) throws IOException {
        try (var generator = json.getFactory().createGenerator(output)) {
            generator.writeStartObject();
            generator.writeNumberField("schemaVersion", 1);
            generator.writeStringField("exportedAt", Instant.now().toString());
            generator.writeObjectField("scope", request.include());
            if (request.from() != null) {
                generator.writeStringField("from", request.from().toString());
            }
            if (request.to() != null) {
                generator.writeStringField("to", request.to().toString());
            }
            if (request.categoryId() != null) {
                generator.writeStringField("categoryId", request.categoryId().toString());
            }
            generator.writeObjectField("limitations", List.of("不含媒体原文件，不可作为完整备份"));
            int remaining = MAX_RECORDS;
            for (String section : request.include()) {
                generator.writeArrayFieldStart(section);
                remaining -= writeSection(section, request, categoryIds, remaining, generator::writeObject);
                generator.writeEndArray();
            }
            generator.writeEndObject();
        }
    }

    private void writeMarkdown(BoundedBuffer output, TextExportRequest request, List<Long> categoryIds) throws IOException {
        try (var writer = new OutputStreamWriter(output, StandardCharsets.UTF_8)) {
            var markdown = new MarkdownExportWriter(writer);
            markdown.writeIntroduction(request);
            int remaining = MAX_RECORDS;
            for (String section : request.include()) {
                markdown.startSection(section);
                remaining -= writeSection(section, request, categoryIds, remaining, markdown::writeRecord);
            }
        }
    }

    private int writeSection(
        String section,
        TextExportRequest request,
        List<Long> categoryIds,
        int remaining,
        RecordWriter writer
    ) throws IOException {
        LocalDate from = request.from();
        LocalDate to = request.to();
        return switch (section) {
            case "diaries" -> writePages(remaining, writer,
                page -> diaries.page(page, PAGE_SIZE, null, from, to, null));
            case "studyRecords" -> writePages(remaining, writer,
                page -> studies.page(page, PAGE_SIZE, from, to, null, null, null));
            case "events" -> writePages(remaining, writer,
                page -> events.page(page, PAGE_SIZE, from, to, null));
            case "knowledge" -> writePages(remaining, writer,
                page -> notes.pageForExport(page, PAGE_SIZE, from, to, categoryIds));
            case "yearProfiles" -> writeRows(remaining, writer, years.list().stream()
                .filter(year -> (from == null || year.year() >= from.getYear())
                    && (to == null || year.year() <= to.getYear()))
                .toList());
            case "monthProfiles" -> writeRows(remaining, writer, months.listOwnedNonEmptyProfiles().stream()
                .filter(row -> {
                    var period = YearMonth.of(row.year(), row.month());
                    return (from == null || !period.isBefore(YearMonth.from(from)))
                        && (to == null || !period.isAfter(YearMonth.from(to)));
                })
                .toList());
            case "stages" -> writeRows(remaining, writer, stages.listWithMediaLinks().stream()
                .filter(stage -> (to == null || !stage.startDate().isAfter(to))
                    && (from == null || stage.endDate() == null || !stage.endDate().isBefore(from)))
                .toList());
            default -> throw new IllegalArgumentException("Unknown export section: " + section);
        };
    }

    private List<Long> resolveExportCategoryIds(Long categoryId) {
        if (categoryId == null) {
            return List.of();
        }
        var category = flattenCategories(categories.tree())
            .filter(node -> node.id().equals(categoryId))
            .findFirst()
            .orElseThrow(() -> new BusinessException(ApiResponse.NOT_FOUND, "知识分类不存在"));
        return flattenCategories(List.of(category)).map(KnowledgeCategoryVO::id).toList();
    }

    private Stream<KnowledgeCategoryVO> flattenCategories(List<KnowledgeCategoryVO> nodes) {
        return nodes.stream().flatMap(node -> Stream.concat(Stream.of(node), flattenCategories(node.children())));
    }

    private int writePages(
        int remaining,
        RecordWriter writer,
        LongFunction<? extends PageResponse<?>> loadPage
    ) throws IOException {
        var first = loadPage.apply(1);
        if (first.total() > remaining) {
            throw exportLimitExceeded();
        }
        int written = writeRows(remaining, writer, first.records());
        for (long page = 2; page <= first.pages(); page++) {
            written += writeRows(remaining - written, writer, loadPage.apply(page).records());
        }
        return written;
    }

    private int writeRows(int remaining, RecordWriter writer, List<?> rows) throws IOException {
        if (rows.size() > remaining) {
            throw exportLimitExceeded();
        }
        for (Object row : rows) {
            writer.write(row);
        }
        return rows.size();
    }

    @FunctionalInterface
    private interface RecordWriter {
        void write(Object record) throws IOException;
    }

    private static BusinessException exportLimitExceeded() {
        return new BusinessException(ApiResponse.PAYLOAD_TOO_LARGE,
            "导出超过 5000 条或 16 MiB，请缩小导出范围");
    }

    private static class BoundedBuffer extends ByteArrayOutputStream {
        @Override
        public synchronized void write(int value) {
            checkByteLimit(1);
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] bytes, int start, int length) {
            checkByteLimit(length);
            super.write(bytes, start, length);
        }

        private void checkByteLimit(int added) {
            if (added > MAX_BYTES - size()) {
                throw exportLimitExceeded();
            }
        }
    }
}
