package cn.mengw21.mylife.module.cleanup;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.diary.entity.DiaryMediaLink;
import cn.mengw21.mylife.module.diary.mapper.DiaryMediaLinkMapper;
import cn.mengw21.mylife.module.event.entity.EventMediaLink;
import cn.mengw21.mylife.module.event.mapper.EventMediaLinkMapper;
import cn.mengw21.mylife.module.knowledge.note.entity.KnowledgeNoteMediaLink;
import cn.mengw21.mylife.module.knowledge.note.mapper.KnowledgeNoteMediaLinkMapper;
import cn.mengw21.mylife.module.media.service.MediaReferenceGuard;
import cn.mengw21.mylife.module.monthprofile.mapper.MonthProfileMapper;
import cn.mengw21.mylife.module.stage.entity.LifeStage;
import cn.mengw21.mylife.module.stage.entity.LifeStageMediaLink;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMapper;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMediaLinkMapper;
import cn.mengw21.mylife.module.yearprofile.entity.YearProfile;
import cn.mengw21.mylife.module.yearprofile.mapper.YearProfileMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 跨模块的照片使用检查集中在清理边界，媒体服务不必依赖各类业务记录。 */
@Component
@RequiredArgsConstructor
public class RecordMediaReferenceGuard implements MediaReferenceGuard {
    private final DiaryMediaLinkMapper diaryMediaLinkMapper;
    private final LifeStageMediaLinkMapper lifeStageMediaLinkMapper;
    private final KnowledgeNoteMediaLinkMapper knowledgeNoteMediaLinkMapper;
    private final EventMediaLinkMapper eventMediaLinkMapper;
    private final LifeStageMapper lifeStageMapper;
    private final YearProfileMapper yearProfileMapper;
    private final MonthProfileMapper monthProfileMapper;

    @Override
    public void requireMediaUnreferenced(Long mediaId) {
        long referenceCount = diaryMediaLinkMapper.selectCount(
            Wrappers.<DiaryMediaLink>lambdaQuery().eq(DiaryMediaLink::getMediaId, mediaId)
        ) + lifeStageMediaLinkMapper.selectCount(
            Wrappers.<LifeStageMediaLink>lambdaQuery().eq(LifeStageMediaLink::getMediaId, mediaId)
        ) + knowledgeNoteMediaLinkMapper.selectCount(
            Wrappers.<KnowledgeNoteMediaLink>lambdaQuery().eq(KnowledgeNoteMediaLink::getMediaId, mediaId)
        ) + eventMediaLinkMapper.selectCount(
            Wrappers.<EventMediaLink>lambdaQuery().eq(EventMediaLink::getMediaId, mediaId)
        ) + lifeStageMapper.selectCount(
            Wrappers.<LifeStage>lambdaQuery().eq(LifeStage::getCoverMediaId, mediaId)
        ) + yearProfileMapper.selectCount(
            Wrappers.<YearProfile>lambdaQuery().eq(YearProfile::getCoverMediaId, mediaId)
        );
        if (referenceCount > 0 || monthProfileMapper.hasCoverReference(mediaId)) {
            throw new BusinessException(ApiResponse.CONFLICT, "照片仍被引用，无法删除");
        }
    }
}
