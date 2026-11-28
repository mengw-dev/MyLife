package cn.mengw21.mylife.module.yearprofile.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.yearprofile.dto.YearProfileSaveRequest;
import cn.mengw21.mylife.module.yearprofile.entity.YearProfile;
import cn.mengw21.mylife.module.yearprofile.mapper.YearProfileMapper;
import cn.mengw21.mylife.module.yearprofile.service.YearProfileService;
import cn.mengw21.mylife.module.yearprofile.vo.YearProfileVO;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 按账号和年份的唯一键保存年度资料。 */
@Service
@RequiredArgsConstructor
public class YearProfileServiceImpl implements YearProfileService {

    private final YearProfileMapper yearProfileMapper;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final AccountWriteLock accountWriteLock;

    @Override
    @Transactional(readOnly = true)
    public List<YearProfileVO> list() {
        return list(1000, 9999);
    }

    @Override
    @Transactional(readOnly = true)
    public List<YearProfileVO> list(int fromYear, int toYear) {
        Long userId = CurrentUser.requireUserId();
        if (fromYear < 1000 || toYear > 9999 || fromYear > toYear) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "年度资料查询范围无效");
        }
        return yearProfileMapper.selectList(
                Wrappers.<YearProfile>lambdaQuery()
                    .eq(YearProfile::getUserId, userId)
                    .between(YearProfile::getYear, fromYear, toYear)
                    .orderByDesc(YearProfile::getYear)
            ).stream()
            .map(this::toYearProfileVO)
            .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public YearProfileVO upsert(Integer year, YearProfileSaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        // 封面照片归属校验（可选引用）
        mediaOwnershipGuard.lockOwnedMediaFileIfPresent(userId, request.coverMediaId());

        YearProfile profile = new YearProfile();
        profile.setUserId(userId);
        profile.setYear(year);
        profile.setTitle(request.title());
        profile.setSummary(request.summary());
        profile.setCoverMediaId(request.coverMediaId());
        yearProfileMapper.upsert(profile);
        YearProfile savedProfile = yearProfileMapper.selectOne(
            Wrappers.<YearProfile>lambdaQuery()
                .eq(YearProfile::getUserId, userId)
                .eq(YearProfile::getYear, year)
        );
        return toYearProfileVO(savedProfile);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Integer year) {
        long userId = accountWriteLock.lockCurrentUser();
        // 不存在时删除 0 行，幂等成功
        yearProfileMapper.delete(Wrappers.<YearProfile>lambdaQuery()
            .eq(YearProfile::getUserId, userId)
            .eq(YearProfile::getYear, year));
    }

    private YearProfileVO toYearProfileVO(YearProfile profile) {
        return new YearProfileVO(
            profile.getId(),
            profile.getYear(),
            profile.getTitle(),
            profile.getSummary(),
            profile.getCoverMediaId(),
            profile.getCreatedAt(),
            profile.getUpdatedAt()
        );
    }
}
