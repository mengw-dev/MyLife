package cn.mengw21.mylife.module.trial.illustration;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 随大学四年模板发布的插图清单和 WebP 资源。 */
@Service
public class CollegeLifeIllustrations {

    private static final String TEMPLATE_KEY = "college-life";
    private static final String RESOURCE_DIRECTORY = "trial/college-life-illustrations/";

    private final UserMapper userMapper;
    private final Catalog catalog;

    public CollegeLifeIllustrations(UserMapper userMapper, ObjectMapper objectMapper) throws IOException {
        this.userMapper = userMapper;
        try (var input = new ClassPathResource(RESOURCE_DIRECTORY + "manifest.json").getInputStream()) {
            List<Illustration> illustrations = objectMapper.readValue(input, new TypeReference<>() { });
            catalog = new Catalog(illustrations.stream()
                .collect(Collectors.toUnmodifiableMap(Illustration::date, Function.identity())));
        }
    }

    public Optional<Catalog> findForCurrentTrial() {
        Long templateUserId = CurrentUser.getTrialTemplateUserId();
        if (templateUserId == null || !userMapper.exists(Wrappers.<User>lambdaQuery()
            .eq(User::getId, templateUserId)
            .eq(User::getTrialTemplateKey, TEMPLATE_KEY)
            .eq(User::getStatus, User.STATUS_ACTIVE))) {
            return Optional.empty();
        }
        return Optional.of(catalog);
    }

    public Resource requireCurrentTrialContent(LocalDate illustrationId) {
        if (findForCurrentTrial().filter(available -> available.contains(illustrationId)).isEmpty()) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "插图不存在");
        }
        return requirePackagedContent(illustrationId);
    }

    public Catalog catalog() {
        return catalog;
    }

    /** 调用方先按使用场景校验归属。 */
    public Resource requirePackagedContent(LocalDate illustrationId) {
        Resource content = new ClassPathResource(RESOURCE_DIRECTORY + illustrationId + ".webp");
        if (!content.exists()) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "插图不存在");
        }
        return content;
    }

    public record Catalog(Map<LocalDate, Illustration> illustrations) {
        public boolean contains(LocalDate date) {
            return illustrations.containsKey(date);
        }

        public List<LocalDate> datesBetween(LocalDate start, LocalDate end) {
            return illustrations.keySet().stream()
                .filter(date -> !date.isBefore(start) && !date.isAfter(end))
                .sorted()
                .toList();
        }

        public LocalDate idForDiary(LocalDate date, String title) {
            Illustration illustration = illustrations.get(date);
            return illustration != null && illustration.diaryTitle().equals(title) ? date : null;
        }

        public boolean isYearCover(LocalDate date) {
            Illustration illustration = illustrations.get(date);
            return illustration != null && illustration.yearCover();
        }

        public boolean isMonthCover(LocalDate date) {
            Illustration illustration = illustrations.get(date);
            return illustration != null && illustration.monthCover();
        }
    }

    public record Illustration(
        LocalDate date,
        String diaryTitle,
        boolean yearCover,
        boolean monthCover
    ) {
        public Illustration {
            if (date == null || diaryTitle == null || diaryTitle.isBlank()) {
                throw new IllegalArgumentException("插图清单需要日期和日记标题");
            }
        }
    }
}
