package cn.mengw21.mylife.module.trial.seed;

import cn.mengw21.mylife.module.diary.DiaryWeather;
import cn.mengw21.mylife.module.diary.entity.Diary;
import cn.mengw21.mylife.module.diary.mapper.DiaryMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

@Component
@RequiredArgsConstructor
class CollegeLifeWeatherSeed {

    private final DiaryMapper diaryMapper;

    /** 仅由大学四年模板初始化流程调用，调用方已锁定模板账号。 */
    void fillMissingWeather(long templateUserId) {
        List<Diary> diaries = diaryMapper.selectList(
            Wrappers.<Diary>lambdaQuery()
                .select(Diary::getId, Diary::getRecordDate, Diary::getWeatherCode)
                .eq(Diary::getUserId, templateUserId)
                .orderByAsc(Diary::getId)
        );
        Map<LocalDate, DiaryWeather> byDate = new HashMap<>();
        for (Diary diary : diaries) {
            if (diary.getWeatherCode() != null) {
                byDate.putIfAbsent(diary.getRecordDate(), diary.getWeatherCode());
            }
        }

        // 同日复用已填天气，按天气批量更新，避免逐篇执行 SQL。
        Map<DiaryWeather, List<Long>> missing = new EnumMap<>(DiaryWeather.class);
        for (Diary diary : diaries) {
            if (diary.getWeatherCode() == null) {
                DiaryWeather weather = byDate.computeIfAbsent(
                    diary.getRecordDate(), CollegeLifeWeatherSeed::weatherFor
                );
                missing.computeIfAbsent(weather, ignored -> new ArrayList<>()).add(diary.getId());
            }
        }
        missing.forEach((weather, ids) -> diaryMapper.update(
            null,
            Wrappers.<Diary>lambdaUpdate()
                .eq(Diary::getUserId, templateUserId)
                .in(Diary::getId, ids)
                .isNull(Diary::getWeatherCode)
                .set(Diary::getWeatherCode, weather)
        ));
    }

    // 按日期固定随机种子，新建与补齐模板结果一致。这里只生成演示数据。
    private static DiaryWeather weatherFor(LocalDate date) {
        int draw = new SplittableRandom(date.toEpochDay()).nextInt(100);
        if (draw < 35) {
            return DiaryWeather.SUNNY;
        }
        if (draw < 58) {
            return DiaryWeather.CLOUDY;
        }
        if (draw < 70) {
            return DiaryWeather.OVERCAST;
        }
        if (draw < 76) {
            return DiaryWeather.WINDY;
        }
        if (draw < 81) {
            return DiaryWeather.FOG;
        }
        return switch (date.getMonthValue()) {
            case 12, 1, 2 -> draw < 87 ? DiaryWeather.LIGHT_RAIN
                : draw < 97 ? DiaryWeather.LIGHT_SNOW : DiaryWeather.HEAVY_SNOW;
            case 5, 6, 7, 8, 9 -> draw < 90 ? DiaryWeather.LIGHT_RAIN
                : draw < 95 ? DiaryWeather.HEAVY_RAIN : DiaryWeather.THUNDERSTORM;
            default -> draw < 96 ? DiaryWeather.LIGHT_RAIN
                : draw < 99 ? DiaryWeather.HEAVY_RAIN : DiaryWeather.RAINBOW;
        };
    }
}
