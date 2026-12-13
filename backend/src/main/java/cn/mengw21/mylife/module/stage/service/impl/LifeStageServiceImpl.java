package cn.mengw21.mylife.module.stage.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.stage.dto.LifeStageMediaRequest;
import cn.mengw21.mylife.module.stage.dto.LifeStageOrderRequest;
import cn.mengw21.mylife.module.stage.dto.LifeStageSaveRequest;
import cn.mengw21.mylife.module.stage.entity.LifeStage;
import cn.mengw21.mylife.module.stage.entity.LifeStageMediaLink;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMapper;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMediaLinkMapper;
import cn.mengw21.mylife.module.stage.service.LifeStageService;
import cn.mengw21.mylife.module.stage.vo.LifeStageVO;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 人生阶段服务实现
 */
@Service
@RequiredArgsConstructor
public class LifeStageServiceImpl implements LifeStageService {

    private final LifeStageMapper lifeStageMapper;
    private final LifeStageMediaLinkMapper lifeStageMediaLinkMapper;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final AccountWriteLock accountWriteLock;

    @Override
    public List<LifeStageVO> list() {
        return findOwnedLifeStages().stream().map(stage -> toLifeStageVO(stage, null)).toList();
    }

    @Override
    public List<LifeStageVO> listWithMediaLinks() {
        List<LifeStage> stages = findOwnedLifeStages();
        if (stages.isEmpty()) {
            return List.of();
        }
        var linksByStage = lifeStageMediaLinkMapper.selectList(Wrappers.<LifeStageMediaLink>lambdaQuery()
                .in(LifeStageMediaLink::getStageId, stages.stream().map(LifeStage::getId).toList())
                .orderByAsc(LifeStageMediaLink::getId))
            .stream()
            .collect(Collectors.groupingBy(LifeStageMediaLink::getStageId,
                Collectors.mapping(LifeStageMediaLink::getMediaId, Collectors.toList())));
        return stages.stream().map(stage -> toLifeStageVO(stage, linksByStage.getOrDefault(stage.getId(), List.of()))).toList();
    }

    private List<LifeStage> findOwnedLifeStages() {
        return lifeStageMapper.selectList(
            Wrappers.<LifeStage>lambdaQuery()
                .eq(LifeStage::getUserId, CurrentUser.requireUserId())
                .orderByAsc(LifeStage::getSortOrder)
                .orderByAsc(LifeStage::getId)
        );
    }

    @Override
    public LifeStageVO getDetail(Long id) {
        LifeStage stage = requireOwnedLifeStage(CurrentUser.requireUserId(), id);
        List<LifeStageMediaLink> links = lifeStageMediaLinkMapper.selectList(
            Wrappers.<LifeStageMediaLink>lambdaQuery()
                .eq(LifeStageMediaLink::getStageId, id)
                .orderByAsc(LifeStageMediaLink::getId)
        );
        List<Long> mediaIds = links.stream()
            .map(LifeStageMediaLink::getMediaId)
            .toList();
        return toLifeStageVO(stage, mediaIds);
    }

    @Override
    @Transactional
    public Long create(LifeStageSaveRequest request) {
        validateDateRange(request.startDate(), request.endDate());
        long userId = accountWriteLock.lockCurrentUser();
        mediaOwnershipGuard.lockOwnedMediaFileIfPresent(userId, request.coverMediaId());

        LifeStage stage = new LifeStage();
        stage.setUserId(userId);
        applyLifeStageFields(stage, request);
        lifeStageMapper.insert(stage);
        return stage.getId();
    }

    @Override
    @Transactional
    public void update(Long id, LifeStageSaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        LifeStage stage = requireOwnedLifeStage(userId, id);
        var expected = request.expected();
        if (expected != null && (!Objects.equals(expected.name(), stage.getName())
            || !Objects.equals(expected.startDate(), stage.getStartDate())
            || !Objects.equals(expected.endDate(), stage.getEndDate())
            || !Objects.equals(expected.description(), stage.getDescription())
            || !Objects.equals(expected.coverMediaId(), stage.getCoverMediaId())
            || !Objects.equals(expected.sortOrder(), stage.getSortOrder()))) {
            throw new BusinessException(ApiResponse.CONFLICT, "阶段已在另一处修改，请保留当前输入并重新读取后核对");
        }
        validateDateRange(request.startDate(), request.endDate());
        mediaOwnershipGuard.lockOwnedMediaFileIfPresent(userId, request.coverMediaId());

        applyLifeStageFields(stage, request);
        lifeStageMapper.updateById(stage);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        long userId = accountWriteLock.lockCurrentUser();
        LifeStage stage = requireOwnedLifeStage(userId, id);
        // 阶段照片关联随外键级联删除；日记/学习记录/事件的 stage_id 由外键置空
        lifeStageMapper.deleteById(stage.getId());
    }

    @Override
    @Transactional
    public void updateOrder(LifeStageOrderRequest request) {
        List<Long> ids = request.items().stream().map(LifeStageOrderRequest.OrderItem::id).toList();
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "排序项不能包含重复的阶段");
        }
        long userId = accountWriteLock.lockCurrentUser();
        Long ownedCount = lifeStageMapper.selectCount(
            Wrappers.<LifeStage>lambdaQuery()
                .eq(LifeStage::getUserId, userId)
                .in(LifeStage::getId, ids)
        );
        if (ownedCount != ids.size()) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "阶段不存在");
        }
        LocalDateTime updatedAt = LocalDateTime.now(ZoneOffset.UTC);
        for (LifeStageOrderRequest.OrderItem item : request.items()) {
            lifeStageMapper.update(null, Wrappers.<LifeStage>lambdaUpdate()
                .eq(LifeStage::getUserId, userId)
                .eq(LifeStage::getId, item.id())
                .set(LifeStage::getSortOrder, item.sortOrder())
                .set(LifeStage::getUpdatedAt, updatedAt));
        }
    }

    @Override
    @Transactional
    public void replaceMediaLinks(Long id, LifeStageMediaRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        requireOwnedLifeStage(userId, id);
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(userId, mediaIds);

        lifeStageMediaLinkMapper.delete(
            Wrappers.<LifeStageMediaLink>lambdaQuery().eq(LifeStageMediaLink::getStageId, id)
        );
        for (Long mediaId : mediaIds.stream().distinct().toList()) {
            LifeStageMediaLink link = new LifeStageMediaLink();
            link.setStageId(id);
            link.setMediaId(mediaId);
            lifeStageMediaLinkMapper.insert(link);
        }
    }

    /**
     * 校验阶段存在且属于当前用户（跨用户 → 404，不暴露资源存在性）
     */
    private LifeStage requireOwnedLifeStage(long userId, Long id) {
        LifeStage stage = lifeStageMapper.selectOne(
            Wrappers.<LifeStage>lambdaQuery()
                .eq(LifeStage::getId, id)
                .eq(LifeStage::getUserId, userId)
        );
        if (stage == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "阶段不存在");
        }
        return stage;
    }

    /**
     * 业务规则：start_date 必须 ≤ end_date（end_date 为空表示持续中）
     */
    private void validateDateRange(LocalDate startDate, LocalDate endDate) {
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "开始日期不能晚于结束日期");
        }
    }

    private void applyLifeStageFields(LifeStage stage, LifeStageSaveRequest request) {
        stage.setName(request.name());
        stage.setStartDate(request.startDate());
        stage.setEndDate(request.endDate());
        stage.setDescription(request.description());
        stage.setCoverMediaId(request.coverMediaId());
        stage.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
    }

    private LifeStageVO toLifeStageVO(LifeStage stage, List<Long> mediaIds) {
        return new LifeStageVO(
            stage.getId(),
            stage.getName(),
            stage.getStartDate(),
            stage.getEndDate(),
            stage.getDescription(),
            stage.getCoverMediaId(),
            stage.getSortOrder(),
            mediaIds,
            stage.getCreatedAt(),
            stage.getUpdatedAt()
        );
    }
}
