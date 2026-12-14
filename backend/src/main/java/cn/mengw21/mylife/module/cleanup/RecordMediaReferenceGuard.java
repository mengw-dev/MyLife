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
import cn.mengw21.mylife.module.yearprofile.highlight.YearHighlights;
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
    private final YearHighlights yearHighlights;

    @Override
    public void requireMediaUnreferenced(Long mediaId) {
        boolean linked = diaryMediaLinkMapper.exists(
                Wrappers.<DiaryMediaLink>lambdaQuery().eq(DiaryMediaLink::getMediaId, mediaId))
            || lifeStageMediaLinkMapper.exists(
                Wrappers.<LifeStageMediaLink>lambdaQuery().eq(LifeStageMediaLink::getMediaId, mediaId))
            || knowledgeNoteMediaLinkMapper.exists(
                Wrappers.<KnowledgeNoteMediaLink>lambdaQuery().eq(KnowledgeNoteMediaLink::getMediaId, mediaId))
            || eventMediaLinkMapper.exists(
                Wrappers.<EventMediaLink>lambdaQuery().eq(EventMediaLink::getMediaId, mediaId))
            || lifeStageMapper.exists(Wrappers.<LifeStage>lambdaQuery().eq(LifeStage::getCoverMediaId, mediaId))
            || yearProfileMapper.exists(Wrappers.<YearProfile>lambdaQuery().eq(YearProfile::getCoverMediaId, mediaId))
            || monthProfileMapper.hasCoverReference(mediaId);
        if (linked) {
            throw new BusinessException(ApiResponse.CONFLICT, "照片仍被引用，无法删除");
        }
    }

    @Override
    public void removeAnnualHighlights(long userId, long mediaId) {
        yearHighlights.removePhoto(userId, mediaId);
    }
}
