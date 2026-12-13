package cn.mengw21.mylife.module.importdata.archive;

import cn.mengw21.mylife.common.exception.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ArchivePackageReaderTest {

    @TempDir
    Path directory;
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final ArchivePackageReader reader = new ArchivePackageReader(json);

    @Test
    void acceptsLegacyArchivesAndIgnoresExportTimeInReceiptFingerprint() throws Exception {
        var original = json.readTree(manifest(1, null)).deepCopy();
        var later = ((com.fasterxml.jackson.databind.node.ObjectNode) original).deepCopy();
        later.put("exportedAt", "2026-12-10T10:01:00Z");
        Path first = archive(json.writeValueAsBytes(original), new byte[]{1, 2, 3}, false);
        Path second = archive(json.writeValueAsBytes(later), new byte[]{1, 2, 3}, true);
        try (var a = new ZipFile(first.toFile()); var b = new ZipFile(second.toFile())) {
            assertEquals(1, reader.read(a).manifest().schemaVersion());
            assertEquals(reader.read(a).fingerprint(), reader.read(b).fingerprint());
        }
    }

    @Test
    void detectsWhenBytesDifferFromManifestEvenThoughZipWasRepacked() throws Exception {
        byte[] original = {1, 2, 3};
        String sha256 = HexFormat.of().formatHex(ArchivePackageReader.newDigest().digest(original));
        byte[] data = manifest(2, sha256);
        Path valid = archive(data, original, false);
        Path changed = archive(data, new byte[]{1, 2, 4}, false);
        try (var good = new ZipFile(valid.toFile()); var bad = new ZipFile(changed.toFile())) {
            assertEquals(2, reader.read(good).manifest().schemaVersion());
            assertThrows(BusinessException.class, () -> reader.read(bad));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"unexpected.txt", "../unexpected.txt"})
    void rejectsAnUnlistedEntryEvenWithAValidManifest(String extraName) throws Exception {
        Path path = Files.createTempFile(directory, "unexpected-entry-", ".zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
            write(zip, "records.json", manifest(1, null));
            write(zip, "photos/42.png", new byte[]{1, 2, 3});
            write(zip, extraName, new byte[]{4});
        }
        try (var zip = new ZipFile(path.toFile())) {
            assertThrows(BusinessException.class, () -> reader.read(zip));
        }
    }

    private byte[] manifest(int version, String sha256) throws IOException {
        var root = json.createObjectNode();
        root.put("schemaVersion", version);
        root.put("exportedAt", "2026-12-10T10:00:00Z");
        for (String name : new String[]{"diaries", "studyRecords", "events", "knowledgeNotes",
            "yearProfiles", "monthProfiles", "lifeStages", "knowledgeCategories"}) {
            root.putArray(name);
        }
        var photo = root.putArray("photos").addObject();
        photo.put("path", "photos/42.png");
        if (sha256 != null) photo.put("sha256", sha256);
        photo.putPOJO("metadata", Map.of("id", "42", "sizeBytes", 3, "originalName", "photo.png",
            "mimeType", "image/png"));
        return json.writeValueAsBytes(root);
    }

    private Path archive(byte[] manifest, byte[] photo, boolean photoFirst) throws IOException {
        Path path = Files.createTempFile(directory, "archive-", ".zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
            if (photoFirst) write(zip, "photos/42.png", photo);
            write(zip, "records.json", manifest);
            if (!photoFirst) write(zip, "photos/42.png", photo);
        }
        return path;
    }

    private void write(ZipOutputStream zip, String name, byte[] contents) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(contents);
        zip.closeEntry();
    }
}
