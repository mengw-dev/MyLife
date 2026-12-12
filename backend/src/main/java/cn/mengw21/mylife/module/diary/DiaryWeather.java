package cn.mengw21.mylife.module.diary;

import com.fasterxml.jackson.annotation.JsonCreator;

/** 用户手动选择的天气。未记录时保留 null。 */
public enum DiaryWeather {
    SUNNY("晴天"),
    CLOUDY("多云"),
    OVERCAST("阴天"),
    FOG("雾"),
    LIGHT_RAIN("小雨"),
    HEAVY_RAIN("大雨"),
    THUNDERSTORM("雷雨"),
    LIGHT_SNOW("小雪"),
    HEAVY_SNOW("大雪"),
    WINDY("大风"),
    RAINBOW("雨后彩虹");

    private final String label;

    DiaryWeather(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    @JsonCreator
    public static DiaryWeather fromCode(String code) {
        return valueOf(code);
    }
}
