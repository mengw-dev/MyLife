package cn.mengw21.mylife.module.importdata.archive;

import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.media.service.MediaService;
import cn.mengw21.mylife.module.monthprofile.service.MonthProfileService;
import cn.mengw21.mylife.module.yearprofile.service.YearProfileService;
import cn.mengw21.mylife.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipFile;

@Service
@RequiredArgsConstructor
public class ArchiveImportService {

    // 与 40901（繁忙、可原样重试）区分；仅预检依据已变化时要求重新确认。
    private static final int PREVIEW_CHANGED = 40910;

    private final AccountWriteLock accounts;
    private final ArchivePackageReader packages;
    private final ArchiveRecordTransfer records;
    private final MediaService media;
    private final MonthProfileService months;
    private final YearProfileService years;
    private final JdbcTemplate jdbc;

    @Transactional(readOnly = true)
    public ArchiveImportOverview inspect(ZipFile file) throws IOException {
        long userId = CurrentUser.requireUserId();
        var archive = packages.read(file);
        var receipt = findReceipt(userId, archive.fingerprint());
        if (receipt != null) {
            return overview(userId, archive, receipt, true);
        }
        requirePhotoSpace(archive.manifest());
        var conflicts = findExistingPeriods(archive.manifest());
        records.transfer(file, archive.manifest(), userId, false, conflicts);
        return overview(userId, archive, conflicts, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public ArchiveImportOverview apply(ZipFile file, String confirmation) throws IOException {
        var archive = packages.read(file);
        long userId = accounts.lockCurrentUser();
        var receipt = findReceipt(userId, archive.fingerprint());
        if (receipt != null) {
            // read 已核对清单和每张原图的指纹。重复确认不再解码照片或按新规则重验旧记录。
            return overview(userId, archive, receipt, true);
        }

        var conflicts = findExistingPeriods(archive.manifest());
        if (!confirmKey(userId, archive.fingerprint(), conflicts).equals(confirmation)) {
            throw new BusinessException(PREVIEW_CHANGED, "资料包或已存在的回顾发生变化，请重新检查后确认");
        }
        requirePhotoSpace(archive.manifest());
        records.transfer(file, archive.manifest(), userId, true, conflicts);
        jdbc.update("""
            INSERT INTO archive_import_receipt (user_id, fingerprint, skipped_periods)
            VALUES (?, ?, ?)
            """, userId, archive.fingerprint(), String.join("\n", conflicts));
        return overview(userId, archive, conflicts, true);
    }

    private ArchiveImportOverview overview(
        long userId,
        ArchivePackageReader.CheckedPackage archive,
        Set<String> conflicts,
        boolean imported
    ) {
        return new ArchiveImportOverview(
            archive.fingerprint(),
            confirmKey(userId, archive.fingerprint(), conflicts),
            archive.manifest().schemaVersion(),
            archive.manifest().recordCounts(),
            List.copyOf(conflicts),
            imported
        );
    }

    private void requirePhotoSpace(ArchiveManifest manifest) {
        // 读取器已逐张核过文件大小；有回执的重试不会写入照片，不重复占用配额。
        long bytes = manifest.photos().stream().mapToLong(photo -> photo.metadata().sizeBytes()).sum();
        media.requireAvailableSpace(bytes);
    }

    private Set<String> findExistingPeriods(ArchiveManifest manifest) {
        Set<String> existing = new HashSet<>();
        years.list().forEach(row -> existing.add(String.valueOf(row.year())));
        months.listOwnedNonEmptyProfiles().forEach(row -> existing.add(ArchiveRecordTransfer.monthKey(row.year(), row.month())));
        Set<String> conflicts = new TreeSet<>();
        manifest.yearProfiles().forEach(row -> conflicts.add(String.valueOf(row.year())));
        manifest.monthProfiles().forEach(row -> conflicts.add(ArchiveRecordTransfer.monthKey(row.year(), row.month())));
        conflicts.retainAll(existing);
        return conflicts;
    }

    private Set<String> findReceipt(long userId, String fingerprint) {
        return jdbc.<Set<String>>query("""
            SELECT skipped_periods
            FROM archive_import_receipt
            WHERE user_id = ? AND fingerprint = ?
            """, (result, index) -> new TreeSet<>(result.getString(1).lines().toList()), userId, fingerprint)
            .stream().findFirst().orElse(null);
    }

    private String confirmKey(long userId, String fingerprint, Set<String> conflicts) {
        String text = userId + "\n" + fingerprint + "\n" + String.join("\n", conflicts);
        return HexFormat.of().formatHex(ArchivePackageReader.newDigest().digest(text.getBytes(StandardCharsets.UTF_8)));
    }
}
