package cn.mengw21.mylife.module.cleanup;

import cn.mengw21.mylife.module.auth.service.account.UserCleanupService;
import cn.mengw21.mylife.module.diary.entity.Diary;
import cn.mengw21.mylife.module.diary.mapper.DiaryMapper;
import cn.mengw21.mylife.module.event.entity.ImportantEvent;
import cn.mengw21.mylife.module.event.mapper.ImportantEventMapper;
import cn.mengw21.mylife.module.exportdata.archive.jobs.AccountArchiveJobs;
import cn.mengw21.mylife.module.knowledge.category.entity.KnowledgeCategory;
import cn.mengw21.mylife.module.knowledge.category.mapper.KnowledgeCategoryMapper;
import cn.mengw21.mylife.module.knowledge.note.entity.KnowledgeNote;
import cn.mengw21.mylife.module.knowledge.note.mapper.KnowledgeNoteMapper;
import cn.mengw21.mylife.module.media.entity.MediaFile;
import cn.mengw21.mylife.module.media.mapper.MediaFileMapper;
import cn.mengw21.mylife.module.media.mapper.PendingMediaDeletionMapper;
import cn.mengw21.mylife.module.stage.entity.LifeStage;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMapper;
import cn.mengw21.mylife.module.study.entity.StudyRecord;
import cn.mengw21.mylife.module.study.mapper.StudyRecordMapper;
import cn.mengw21.mylife.module.yearprofile.entity.YearProfile;
import cn.mengw21.mylife.module.yearprofile.mapper.YearProfileMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用户数据清理实现
 * <p>
 * 删除顺序严格遵守外键依赖：
 * <ol>
 *     <li>先删关联业务（学习、事件、日记、笔记、分类、阶段、年度资料），关联表随外键级联清理；</li>
 *     <li>再删媒体记录，事务提交后清理文件；</li>
 *     <li>最后删除用户本体（由调用方执行）。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserCleanupServiceImpl implements UserCleanupService {

    private final StudyRecordMapper studyRecordMapper;
    private final ImportantEventMapper importantEventMapper;
    private final DiaryMapper diaryMapper;
    private final KnowledgeNoteMapper knowledgeNoteMapper;
    private final KnowledgeCategoryMapper knowledgeCategoryMapper;
    private final LifeStageMapper lifeStageMapper;
    private final YearProfileMapper yearProfileMapper;
    private final MediaFileMapper mediaFileMapper;
    private final PendingMediaDeletionMapper pendingDeletions;
    private final AccountArchiveJobs archiveJobs;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUserOwnedData(Long userId) {
        archiveJobs.queueAccountFilesForDeletion(userId);

        // 1. 学习记录 / 重要事件 / 日记（关联表随外键级联删除）
        studyRecordMapper.delete(Wrappers.<StudyRecord>lambdaQuery().eq(StudyRecord::getUserId, userId));
        importantEventMapper.delete(Wrappers.<ImportantEvent>lambdaQuery().eq(ImportantEvent::getUserId, userId));
        diaryMapper.delete(Wrappers.<Diary>lambdaQuery().eq(Diary::getUserId, userId));

        // 2. 知识笔记 / 分类 / 阶段 / 年度资料
        knowledgeNoteMapper.delete(Wrappers.<KnowledgeNote>lambdaQuery().eq(KnowledgeNote::getUserId, userId));
        knowledgeCategoryMapper.delete(
            Wrappers.<KnowledgeCategory>lambdaQuery()
                .eq(KnowledgeCategory::getUserId, userId)
        );
        lifeStageMapper.delete(Wrappers.<LifeStage>lambdaQuery().eq(LifeStage::getUserId, userId));
        yearProfileMapper.delete(Wrappers.<YearProfile>lambdaQuery().eq(YearProfile::getUserId, userId));

        // 3. 文件任务与元数据删除一起提交。物理删除交给后台，注销不等待逐个对象的存储请求。
        int queuedFiles = pendingDeletions.enqueueUserUploads(userId);
        mediaFileMapper.delete(Wrappers.<MediaFile>lambdaQuery().eq(MediaFile::getUserId, userId));
        log.info("用户文件清理已入队，userId={}，queuedFiles={}", userId, queuedFiles);
    }
}
