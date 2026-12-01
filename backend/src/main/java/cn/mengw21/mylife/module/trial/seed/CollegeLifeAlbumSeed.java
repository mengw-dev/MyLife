package cn.mengw21.mylife.module.trial.seed;

import cn.mengw21.mylife.module.media.entity.MediaFile;
import cn.mengw21.mylife.module.media.mapper.MediaFileMapper;
import cn.mengw21.mylife.module.trial.illustration.CollegeLifeIllustrations;
import cn.mengw21.mylife.module.trial.illustration.CollegeLifeIllustrations.Illustration;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class CollegeLifeAlbumSeed {

    private final CollegeLifeIllustrations illustrations;
    private final MediaFileMapper mediaFileMapper;

    /** 调用方持有模板账号的行锁。 */
    void insertMissingIllustrations(long templateUserId) {
        Set<LocalDate> registeredDates = mediaFileMapper.selectList(
            Wrappers.<MediaFile>lambdaQuery()
                .select(MediaFile::getTemplateIllustrationDate)
                .eq(MediaFile::getUserId, templateUserId)
                .isNotNull(MediaFile::getTemplateIllustrationDate)
                .last("FOR UPDATE")
        ).stream()
            .map(MediaFile::getTemplateIllustrationDate)
            .collect(Collectors.toSet());

        illustrations.catalog().illustrations().values().stream()
            .filter(illustration -> !registeredDates.contains(illustration.date()))
            .sorted(Comparator.comparing(Illustration::date))
            .forEach(illustration -> insertIllustration(templateUserId, illustration));
    }

    private void insertIllustration(long templateUserId, Illustration illustration) {
        try {
            byte[] bytes = illustrations.requirePackagedContent(illustration.date()).getContentAsByteArray();
            MediaFile media = new MediaFile();
            media.setUserId(templateUserId);
            media.setTemplateIllustrationDate(illustration.date());
            media.setOriginalName(illustration.date() + " " + illustration.diaryTitle() + ".webp");
            media.setDescription(illustration.diaryTitle());
            media.setMimeType("image/webp");
            media.setSizeBytes((long) bytes.length);
            media.setSha256(MediaFile.sha256(bytes));
            mediaFileMapper.insert(media);
        } catch (IOException exception) {
            throw new UncheckedIOException("无法读取大学四年插图 " + illustration.date(), exception);
        }
    }
}
