package cn.mengw21.mylife.module.media.service;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.media.entity.MediaFile;
import cn.mengw21.mylife.module.media.mapper.MediaFileMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;

/** 在调用方事务中锁定照片，避免建立关联期间照片被删除。 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class MediaOwnershipGuard {

    private final MediaFileMapper mediaFileMapper;

    /** 批量加锁时按 ID 排序，保持加锁顺序一致。 */
    public List<MediaFile> lockOwnedMediaFiles(Long userId, List<Long> mediaIds) {
        if (mediaIds == null || mediaIds.isEmpty()) {
            return Collections.emptyList();
        }
        if (mediaIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "照片 ID 无效");
        }
        List<Long> distinctIds = mediaIds.stream().distinct().sorted().toList();
        List<MediaFile> files = mediaFileMapper.selectList(Wrappers.<MediaFile>lambdaQuery()
            .eq(MediaFile::getUserId, userId)
            .in(MediaFile::getId, distinctIds)
            .orderByAsc(MediaFile::getId)
            .last("FOR UPDATE"));
        if (files.size() != distinctIds.size()) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "照片不存在");
        }
        return files;
    }

    /** 未填写照片 ID 时返回 null。 */
    public MediaFile lockOwnedMediaFileIfPresent(Long userId, Long mediaId) {
        if (mediaId == null) {
            return null;
        }
        return lockOwnedMediaFiles(userId, List.of(mediaId)).getFirst();
    }
}
