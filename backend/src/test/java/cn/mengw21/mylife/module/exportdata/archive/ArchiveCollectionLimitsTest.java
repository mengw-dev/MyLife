package cn.mengw21.mylife.module.exportdata.archive;

import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.ArchiveLimits;
import cn.mengw21.mylife.module.knowledge.category.vo.KnowledgeCategoryVO;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ArchiveCollectionLimitsTest {
    @Test
    void exportCountsDescendantsAndChecksNonPagedCollections() {
        var child = new KnowledgeCategoryVO(2L, "课程", 1L, 0, List.of());
        var root = new KnowledgeCategoryVO(1L, "学习", null, 0, List.of(child));
        int max = ArchiveLimits.MAX_RECORDS;
        assertEquals(max, AccountArchiveService.checkCategoryCount(Collections.nCopies(max / 2, root), 0));
        assertThrows(BusinessException.class,
            () -> AccountArchiveService.checkCategoryCount(Collections.nCopies(max / 2 + 1, root), 0));
        assertThrows(BusinessException.class,
            () -> AccountArchiveService.checkedRows(Collections.nCopies(max + 1, "row")));
    }
}
