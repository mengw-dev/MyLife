package cn.mengw21.mylife.module.timeline.util;

public final class TimelineSnippetNormalizer {
    private TimelineSnippetNormalizer() {}

    public static String normalize(String snippet) {
        return snippet == null ? "" : snippet.replace('<', '‹').replace('>', '›').replaceAll("\\s+", " ").strip();
    }
}
