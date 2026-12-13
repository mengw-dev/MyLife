package cn.mengw21.mylife.module.importdata.archive;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static cn.mengw21.mylife.common.util.ArchiveLimits.MAX_ALL_PHOTO_BYTES;
import static cn.mengw21.mylife.common.util.ArchiveLimits.MAX_MANIFEST_BYTES;
import static cn.mengw21.mylife.common.util.ArchiveLimits.MAX_PHOTO_BYTES;
import static cn.mengw21.mylife.common.util.ArchiveLimits.MAX_RECORDS;

@Component
@RequiredArgsConstructor
class ArchivePackageReader {

    static final long MAX_ARCHIVE_BYTES = 324L * 1024 * 1024;

    private final ObjectMapper json;

    CheckedPackage read(ZipFile zip) throws IOException {
        if (zip.size() > MAX_RECORDS + 1) {
            throw invalid("资料包中的文件过多");
        }
        ZipEntry records = zip.getEntry("records.json");
        if (records == null) {
            throw invalid("缺少 records.json，请选择 MyLife 导出的完整资料 ZIP");
        }

        ObjectNode root;
        ArchiveManifest manifest;
        try (var parser = json.createParser(readEntry(zip, records, MAX_MANIFEST_BYTES))) {
            parser.enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
            root = json.readerFor(ObjectNode.class).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readValue(parser);
            if (root == null || !root.path("schemaVersion").isIntegralNumber()) {
                throw invalid("资料包缺少有效的格式版本");
            }
            int version = root.path("schemaVersion").asInt();
            if (version != 1 && version != 2) {
                throw invalid("当前版本支持格式 1 和 2 的资料包");
            }
            if (version == 1 && !root.has("monthProfiles")) {
                root.putArray("monthProfiles");
            }
            for (String field : Set.of("diaries", "studyRecords", "events", "knowledgeNotes", "yearProfiles",
                "monthProfiles", "lifeStages", "knowledgeCategories", "photos")) {
                if (!root.path(field).isArray() || root.path(field).size() > MAX_RECORDS) {
                    throw invalid("资料清单的记录格式不正确或数量超过上限");
                }
                for (var row : root.path(field)) {
                    if (!row.isObject()) throw invalid("资料清单中的记录格式不正确");
                }
            }
            try (var manifestParser = root.traverse(json)) {
                manifest = json.readerFor(ArchiveManifest.class)
                    .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).readValue(manifestParser);
            }
        }

        Set<String> entries = new HashSet<>();
        entries.add("records.json");
        var fingerprint = newDigest();
        // 导出时间和压缩包顺序可以变化，同一份清单及原图得到同一指纹。
        root.remove("exportedAt");
        json.writeValue(new DigestOutputStream(OutputStream.nullOutputStream(), fingerprint), root);
        long photoBytes = 0;
        for (var photo : manifest.photos()) {
            if (photo.metadata() == null || photo.metadata().id() == null || photo.metadata().id() <= 0
                || photo.path() == null
                || !photo.path().matches("photos/" + photo.metadata().id() + "\\.(jpg|png|gif|webp)")
                || !entries.add(photo.path())) {
                throw invalid("照片路径或资料清单中的照片标识无效");
            }
            ZipEntry entry = zip.getEntry(photo.path());
            Long size = photo.metadata().sizeBytes();
            if (size == null || entry == null || entry.getSize() != size || size <= 0 || size > MAX_PHOTO_BYTES) {
                throw invalid("照片缺失、大小不符或超过单张上限");
            }
            photoBytes += size;
            if (photoBytes > MAX_ALL_PHOTO_BYTES) {
                throw invalid("资料包中的照片总量超过 256 MiB");
            }
            byte[] digest = newDigest().digest(readPhoto(zip, photo.path()));
            if ((manifest.schemaVersion() == 2 || photo.sha256() != null)
                && !HexFormat.of().formatHex(digest).equals(photo.sha256())) {
                throw invalid("照片的 SHA-256 校验失败");
            }
            fingerprint.update(digest);
        }
        if (zip.size() != entries.size() || zip.stream().anyMatch(entry -> !entries.contains(entry.getName()))) {
            throw invalid("资料包含有未列入清单或重复的文件");
        }
        return new CheckedPackage(manifest, HexFormat.of().formatHex(fingerprint.digest()));
    }

    byte[] readPhoto(ZipFile zip, String path) throws IOException {
        return readEntry(zip, zip.getEntry(path), MAX_PHOTO_BYTES);
    }

    private byte[] readEntry(ZipFile zip, ZipEntry entry, int limit) throws IOException {
        long size = entry.getSize();
        if (entry.isDirectory() || size < 0 || size > limit) {
            throw invalid("资料包中的文件长度无效或超过上限");
        }
        try (InputStream input = zip.getInputStream(entry)) {
            byte[] content = input.readNBytes((int) size + 1);
            var crc = new CRC32();
            crc.update(content);
            if (content.length != size || crc.getValue() != entry.getCrc()) {
                throw invalid("资料包中的文件损坏，请重新导出");
            }
            return content;
        }
    }

    static BusinessException invalid(String message) {
        return new BusinessException(ApiResponse.PARAM_ERROR, message);
    }

    static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    record CheckedPackage(ArchiveManifest manifest, String fingerprint) {
    }
}
