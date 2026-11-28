package cn.mengw21.mylife.module.exportdata;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.diary.service.DiaryService;
import cn.mengw21.mylife.module.event.service.ImportantEventService;
import cn.mengw21.mylife.module.study.service.StudyRecordService;
import cn.mengw21.mylife.module.yearprofile.service.YearProfileService;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.function.LongFunction;

@Service
@RequiredArgsConstructor
public class TextExportService {
    static final List<String> SUPPORTED_SECTIONS = List.of("diaries", "studyRecords", "events", "yearProfiles");
    private static final int PAGE_SIZE = 20;
    private static final int MAX_BYTES = 16 * 1024 * 1024;
    private static final int MAX_RECORDS = 5000;

    private final ObjectMapper json;
    private final DiaryService diaries;
    private final StudyRecordService studies;
    private final ImportantEventService events;
    private final YearProfileService years;

    @Transactional(readOnly = true)
    public byte[] exportJson(List<String> include) throws IOException {
        var output = new BoundedBuffer();
        try (JsonGenerator generator = json.getFactory().createGenerator(output)) {
            generator.writeStartObject();
            generator.writeNumberField("schemaVersion", 1);
            generator.writeStringField("exportedAt", Instant.now().toString());
            generator.writeObjectField("scope", include);
            generator.writeObjectField("limitations", List.of("不含媒体原文件，不可作为完整备份"));
            int remaining = MAX_RECORDS;
            for (String section : include) {
                remaining -= switch (section) {
                    case "diaries" -> writeRecordPages(generator, section, remaining,
                        page -> diaries.page(page, PAGE_SIZE, null, null, null, null));
                    case "studyRecords" -> writeRecordPages(generator, section, remaining,
                        page -> studies.page(page, PAGE_SIZE, null, null, null, null, null));
                    case "events" -> writeRecordPages(generator, section, remaining,
                        page -> events.page(page, PAGE_SIZE, null, null, null));
                    case "yearProfiles" -> writeYearProfiles(generator, remaining);
                    default -> throw new BusinessException(ApiResponse.PARAM_ERROR, "导出类型无效");
                };
            }
            generator.writeEndObject();
        }
        return output.toByteArray();
    }

    private int writeRecordPages(JsonGenerator generator, String section, int remaining,
                           LongFunction<? extends PageResponse<?>> load) throws IOException {
        var first = load.apply(1L);
        if (first.total() > remaining) {
            throw exportLimitExceeded();
        }
        generator.writeArrayFieldStart(section);
        for (Object record : first.records()) {
            generator.writeObject(record);
        }
        for (long page = 2; page <= first.pages(); page++) {
            for (Object record : load.apply(page).records()) {
                generator.writeObject(record);
            }
        }
        generator.writeEndArray();
        return (int) first.total();
    }

    private int writeYearProfiles(JsonGenerator generator, int remaining) throws IOException {
        var profiles = years.list();
        if (profiles.size() > remaining) {
            throw exportLimitExceeded();
        }
        generator.writeObjectField("yearProfiles", profiles);
        return profiles.size();
    }

    private static BusinessException exportLimitExceeded() {
        return new BusinessException(ApiResponse.PAYLOAD_TOO_LARGE,
            "导出超过 5000 条或 16 MiB，请分类型导出");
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
