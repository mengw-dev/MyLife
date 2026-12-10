package cn.mengw21.mylife.module.importdata.archive;

import java.util.List;
import java.util.Map;

public record ArchiveImportOverview(
    String fingerprint,
    String confirmation,
    int schemaVersion,
    Map<String, Integer> counts,
    List<String> existingPeriods,
    boolean imported
) {
}
