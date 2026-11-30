package cn.mengw21.mylife.module.trial.seed;

import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.diary.entity.Diary;
import cn.mengw21.mylife.module.diary.mapper.DiaryMapper;
import cn.mengw21.mylife.module.event.entity.ImportantEvent;
import cn.mengw21.mylife.module.event.mapper.ImportantEventMapper;
import cn.mengw21.mylife.module.study.entity.StudyRecord;
import cn.mengw21.mylife.module.study.mapper.StudyRecordMapper;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.service.TimelineDailySummaryService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mylife.trial", name = {"enabled", "college-life-seed-enabled"}, havingValue = "true")
public class CollegeLifeTemplateSeed implements ApplicationRunner {

    private static final String TEMPLATE_KEY = "college-life";
    private static final String RESOURCE_PATH = "trial/college-life.json";

    private final PlatformTransactionManager transactionManager;
    private final ObjectMapper objectMapper;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final DiaryMapper diaryMapper;
    private final StudyRecordMapper studyRecordMapper;
    private final ImportantEventMapper eventMapper;
    private final TimelineDailySummaryService timelineSummaries;

    @Override
    public void run(ApplicationArguments args) {
        try {
            int inserted = new TransactionTemplate(transactionManager).execute(status -> insertTemplateIfMissing());
            if (inserted > 0) {
                log.info("初始化内置体验模板：key={}, records={}", TEMPLATE_KEY, inserted);
            }
        } catch (DuplicateKeyException exception) {
            // 另一个实例可能先提交了整套数据。回滚后重新确认模板标识。
            if (!templateExists()) {
                throw exception;
            }
        }
    }

    private int insertTemplateIfMissing() {
        if (templateExists()) {
            return 0;
        }

        List<TemplateRecord> records = readTemplateRecords();
        // 插入新账号时取得账号行锁。账号、记录和汇总一起提交。
        long userId = insertTemplateUser();
        for (TemplateRecord record : records) {
            switch (record.type()) {
                case DIARY -> insertDiary(userId, record);
                case STUDY -> insertStudyRecord(userId, record);
                case EVENT -> insertImportantEvent(userId, record);
            }
            timelineSummaries.refreshDate(userId, record.type(), record.date());
        }
        return records.size();
    }

    private boolean templateExists() {
        return userMapper.exists(Wrappers.<User>lambdaQuery().eq(User::getTrialTemplateKey, TEMPLATE_KEY));
    }

    private long insertTemplateUser() {
        User template = new User();
        template.setUsername(UUID.randomUUID().toString().replace("-", ""));
        template.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        template.setNickname("大学四年");
        template.setStatus(User.STATUS_ACTIVE);
        template.setTrialTemplateKey(TEMPLATE_KEY);
        userMapper.insert(template);
        return template.getId();
    }

    private List<TemplateRecord> readTemplateRecords() {
        try (var input = new ClassPathResource(RESOURCE_PATH).getInputStream()) {
            List<TemplateRecord> records = objectMapper.readValue(input, new TypeReference<>() { });
            if (records == null || records.isEmpty()) {
                throw new IllegalStateException("大学四年模板至少需要一条记录");
            }
            return List.copyOf(records);
        } catch (IOException exception) {
            throw new UncheckedIOException("无法读取大学四年模板记录", exception);
        }
    }

    private void insertDiary(long userId, TemplateRecord record) {
        Diary diary = new Diary();
        diary.setUserId(userId);
        diary.setTitle(record.title());
        diary.setContent(record.content());
        diary.setRecordDate(record.date());
        diaryMapper.insert(diary);
    }

    private void insertStudyRecord(long userId, TemplateRecord record) {
        StudyRecord study = new StudyRecord();
        study.setUserId(userId);
        study.setTitle(record.title());
        study.setContent(record.content());
        study.setStudyDate(record.date());
        studyRecordMapper.insert(study);
    }

    private void insertImportantEvent(long userId, TemplateRecord record) {
        ImportantEvent event = new ImportantEvent();
        event.setUserId(userId);
        event.setTitle(record.title());
        event.setDescription(record.content());
        event.setEventDate(record.date());
        eventMapper.insert(event);
    }

    private record TemplateRecord(
        EntryType type,
        LocalDate date,
        String title,
        String content
    ) {
        private TemplateRecord {
            if (type == null || date == null || title == null || title.isBlank() || content == null || content.isBlank()) {
                throw new IllegalArgumentException("体验记录需要类型、日期、标题和正文");
            }
        }
    }
}
