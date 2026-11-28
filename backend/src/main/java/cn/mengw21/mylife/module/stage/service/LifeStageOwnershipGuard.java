package cn.mengw21.mylife.module.stage.service;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.stage.entity.LifeStage;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LifeStageOwnershipGuard {

    private final LifeStageMapper lifeStageMapper;

    /** 写入阶段关联前，调用方须先获取同一账号的写锁。 */
    public void verifyOwnedStageIfPresent(long userId, Long stageId) {
        if (stageId == null) {
            return;
        }
        Long ownedCount = lifeStageMapper.selectCount(
            Wrappers.<LifeStage>lambdaQuery()
                .eq(LifeStage::getId, stageId)
                .eq(LifeStage::getUserId, userId)
        );
        if (ownedCount == 0) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "阶段不存在");
        }
    }
}
