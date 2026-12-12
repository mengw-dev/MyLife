package cn.mengw21.mylife.module.trial.seed;

import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.diary.entity.Diary;
import cn.mengw21.mylife.module.diary.mapper.DiaryMapper;
import cn.mengw21.mylife.module.event.entity.ImportantEvent;
import cn.mengw21.mylife.module.event.mapper.ImportantEventMapper;
import cn.mengw21.mylife.module.monthprofile.mapper.MonthProfileMapper;
import cn.mengw21.mylife.module.monthprofile.vo.MonthProfileVO;
import cn.mengw21.mylife.module.study.entity.StudyRecord;
import cn.mengw21.mylife.module.study.mapper.StudyRecordMapper;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.service.TimelineDailySummaryService;
import cn.mengw21.mylife.module.yearprofile.entity.YearProfile;
import cn.mengw21.mylife.module.yearprofile.mapper.YearProfileMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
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
@ConditionalOnProperty(prefix = "mylife.trial", name = "enabled", havingValue = "true")
public class CollegeLifeTemplateSeed implements ApplicationRunner {

    private static final String TEMPLATE_KEY = "college-life";
    private static final String RECORDS_PATH = "trial/college-life.json";
    private static final String YEAR_PROFILES_PATH = "trial/college-life-year-profiles.json";
    private static final String MONTH_PROFILES_PATH = "trial/college-life-month-profiles.json";

    private final PlatformTransactionManager transactionManager;
    private final ObjectMapper objectMapper;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final DiaryMapper diaryMapper;
    private final StudyRecordMapper studyRecordMapper;
    private final ImportantEventMapper eventMapper;
    private final TimelineDailySummaryService timelineSummaries;
    private final YearProfileMapper yearProfileMapper;
    private final MonthProfileMapper monthProfileMapper;
    private final CollegeLifeAlbumSeed albumSeed;
    private final CollegeLifeWeatherSeed weatherSeed;

    @Value("${mylife.trial.college-life-seed-enabled:false}")
    private boolean initializeTemplate;

    @Override
    public void run(ApplicationArguments args) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        try {
            int inserted = transaction.execute(status -> installTemplateData());
            if (inserted > 0) {
                log.info("初始化内置体验模板：key={}, records={}", TEMPLATE_KEY, inserted);
            }
        } catch (DuplicateKeyException exception) {
            // 另一个实例可能先安装了账号。用新事务补齐当前版本的资源。
            if (findTemplateUserId() == null) {
                throw exception;
            }
            transaction.executeWithoutResult(status -> installTemplateData());
        }
    }

    private int installTemplateData() {
        Long installedUserId = findTemplateUserId();
        if (installedUserId != null && userMapper.selectUserIdForUpdate(installedUserId) != null) {
            if (initializeTemplate) {
                insertMissingYearProfiles(installedUserId);
            }
            weatherSeed.fillMissingWeather(installedUserId);
            insertMissingMonthProfiles(installedUserId);
            albumSeed.insertMissingIllustrations(installedUserId);
            return 0;
        }
        if (!initializeTemplate) {
            return 0;
        }

        List<TemplateRecord> records = readTemplateData(RECORDS_PATH, new TypeReference<>() { });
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
        weatherSeed.fillMissingWeather(userId);
        insertMissingYearProfiles(userId);
        insertMissingMonthProfiles(userId);
        albumSeed.insertMissingIllustrations(userId);
        return records.size();
    }

    private Long findTemplateUserId() {
        User template = userMapper.selectOne(Wrappers.<User>lambdaQuery()
            .select(User::getId)
            .eq(User::getTrialTemplateKey, TEMPLATE_KEY));
        return template == null ? null : template.getId();
    }

    private void insertMissingYearProfiles(long userId) {
        List<TemplateYearProfile> profiles = readTemplateData(YEAR_PROFILES_PATH, new TypeReference<>() { });
        for (TemplateYearProfile source : profiles) {
            YearProfile profile = new YearProfile();
            profile.setUserId(userId);
            profile.setYear(source.year());
            profile.setTitle(source.title());
            profile.setSummary(source.summary());
            yearProfileMapper.insertYearProfileIfMissing(profile);
        }
    }

    private void insertMissingMonthProfiles(long userId) {
        List<TemplateMonthProfile> profiles = readTemplateData(MONTH_PROFILES_PATH, new TypeReference<>() { });
        for (TemplateMonthProfile source : profiles) {
            monthProfileMapper.insertIfMissing(
                userId,
                new MonthProfileVO(
                    source.year(),
                    source.month(),
                    source.title(),
                    source.summary(),
                    null
                )
            );
        }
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

    private <T> List<T> readTemplateData(String path, TypeReference<List<T>> type) {
        try (var input = new ClassPathResource(path).getInputStream()) {
            List<T> rows = objectMapper.readValue(input, type);
            if (rows == null || rows.isEmpty()) {
                throw new IllegalStateException("大学四年模板资源为空 " + path);
            }
            return List.copyOf(rows);
        } catch (IOException exception) {
            throw new UncheckedIOException("无法读取大学四年模板资源 " + path, exception);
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
        study.setUnderstanding(record.understanding());
        study.setQuestions(record.questions());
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

    private record TemplateYearProfile(
        int year,
        String title,
        String summary
    ) {
        private TemplateYearProfile {
            if (year < 1000 || year > 9999 || title == null || title.isBlank() || summary == null || summary.isBlank()) {
                throw new IllegalArgumentException("模板年度资料需要有效年份、标题和简介");
            }
        }
    }

    private record TemplateMonthProfile(
        int year,
        int month,
        String title,
        String summary
    ) {
        private TemplateMonthProfile {
            if (year < 1000 || year > 9999 || month < 1 || month > 12
                || title == null || title.isBlank() || title.length() > 120
                || summary == null || summary.isBlank() || summary.length() > 10000) {
                throw new IllegalArgumentException("模板月度资料需要有效的年月、标题和回顾");
            }
        }
    }

    private record TemplateRecord(
        EntryType type,
        LocalDate date,
        String title,
        String content,
        String understanding,
        String questions
    ) {
        private TemplateRecord {
            if (type == null || date == null || title == null || title.isBlank() || content == null || content.isBlank()) {
                throw new IllegalArgumentException("体验记录需要类型、日期、标题和正文");
            }
        }
    }
}
