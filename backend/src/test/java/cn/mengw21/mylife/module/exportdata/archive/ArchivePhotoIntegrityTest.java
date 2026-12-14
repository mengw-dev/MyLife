package cn.mengw21.mylife.module.exportdata.archive;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.media.entity.MediaFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ArchivePhotoIntegrityTest {

    @ParameterizedTest
    @ValueSource(ints = {0, 65535, 65537})
    void lengthChangesAreConflictsNotArchiveSizeLimits(int actualSize) {
        byte[] input = new byte[actualSize];
        var conflict = assertThrows(BusinessException.class, () -> AccountArchiveService.copyVerifiedPhoto(
            new ByteArrayInputStream(input), OutputStream.nullOutputStream(), 65536, MediaFile.sha256(input)
        ));
        assertEquals(ApiResponse.CONFLICT, conflict.getCode());
    }

    @Test
    void copiesEveryChunkAndKeepsIoErrorsDistinctFromBadData() throws IOException {
        var bytes = new byte[65537];
        bytes[bytes.length - 1] = 42;
        var target = new ByteArrayOutputStream();
        String checksum = MediaFile.sha256(bytes);
        assertEquals(checksum, AccountArchiveService.copyVerifiedPhoto(
            new ByteArrayInputStream(bytes), target, bytes.length, checksum
        ));
        assertArrayEquals(bytes, target.toByteArray());
        var closed = OutputStream.nullOutputStream();
        closed.close();
        assertThrows(IOException.class, () -> AccountArchiveService.copyVerifiedPhoto(
            new ByteArrayInputStream(bytes), closed, bytes.length, checksum
        ));
    }
}
