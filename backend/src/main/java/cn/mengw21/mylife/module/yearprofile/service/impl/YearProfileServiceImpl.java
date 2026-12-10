package cn.mengw21.mylife.module.yearprofile.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.review.ReviewRevisions;
import cn.mengw21.mylife.module.yearprofile.dto.YearProfileSaveRequest;
import cn.mengw21.mylife.module.yearprofile.entity.YearProfile;
import cn.mengw21.mylife.module.yearprofile.highlight.YearHighlightSaveRequest;
import cn.mengw21.mylife.module.yearprofile.highlight.YearHighlights;
import cn.mengw21.mylife.module.yearprofile.mapper.YearProfileMapper;
import cn.mengw21.mylife.module.yearprofile.service.YearProfileService;
import cn.mengw21.mylife.module.yearprofile.vo.YearProfileVO;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Stream;

/** 按账号和年份的唯一键保存年度资料。 */
@Service
@RequiredArgsConstructor
public class YearProfileServiceImpl implements YearProfileService {

    private final YearProfileMapper yearProfileMapper;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final AccountWriteLock accountWriteLock;
    private final ReviewRevisions revisions;
    private final YearHighlights highlights;

    @Override
    @Transactional(readOnly = true)
    public List<YearProfileVO> list() {
        long userId = CurrentUser.requireUserId();
        var versions = revisions.listAnnual(userId);
        var selected = highlights.findVisible(userId, 1000, 9999);
        return findOwnedYearProfiles(userId, 1000, 9999).stream()
            .map(profile -> toYearProfileVO(profile).withVersionAndHighlights(
                versions.getOrDefault(profile.getYear(), 0L), selected.getOrDefault(profile.getYear(), List.of())))
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public YearProfileVO readForEditing(int year) {
        long userId = CurrentUser.requireUserId();
        var profile = findOwnedYearProfiles(userId, year, year).stream().findFirst()
            .map(this::toYearProfileVO).orElseGet(() -> new YearProfileVO(null, year, null, null, null, null, null, null, null));
        return profile.withVersionAndHighlights(revisions.get(userId, year, ReviewRevisions.ANNUAL),
            highlights.findVisible(userId, year, year).getOrDefault(year, List.of()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<YearProfileVO> listVisibleTimelineProfiles(int fromYear, int toYear) {
        long userId = CurrentUser.requireUserId();
        if (fromYear < 1000 || toYear > 9999 || fromYear > toYear) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "年度资料查询范围无效");
        }

        var ownProfiles = findOwnedYearProfiles(userId, fromYear, toYear);
        Long templateUserId = CurrentUser.getTrialTemplateUserId();
        if (templateUserId == null) {
            return ownProfiles.stream().map(this::toYearProfileVO).toList();
        }

        var visibleProfiles = new TreeMap<Integer, YearProfile>(Comparator.reverseOrder());
        ownProfiles.forEach(profile -> visibleProfiles.put(profile.getYear(), profile));
        yearProfileMapper.selectTemplateYearProfiles(templateUserId, fromYear, toYear)
            .forEach(profile -> visibleProfiles.putIfAbsent(profile.getYear(), profile));
        return visibleProfiles.values().stream().map(this::toYearProfileVO).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public YearProfileVO upsert(Integer year, YearProfileSaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        long version = revisions.advance(userId, year, ReviewRevisions.ANNUAL, request.expectedVersion());
        var items = request.highlights();
        if (items != null) highlights.verifyOwnedRecords(userId, items);
        Stream<Long> selectedPhotos = items == null ? Stream.empty() : items.stream()
            .filter(item -> "photo".equals(item.type())).map(YearHighlightSaveRequest::id);
        mediaOwnershipGuard.lockOwnedMediaFiles(userId,
            Stream.concat(Stream.ofNullable(request.coverMediaId()), selectedPhotos).toList());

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
        if (items != null) highlights.replace(savedProfile.getId(), items);
        return toYearProfileVO(savedProfile).withVersionAndHighlights(version,
            highlights.findVisible(userId, year, year).getOrDefault(year, List.of()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Integer year, Long expectedVersion) {
        long userId = accountWriteLock.lockCurrentUser();
        revisions.advance(userId, year, ReviewRevisions.ANNUAL, expectedVersion);
        // 不存在时删除 0 行，幂等成功
        yearProfileMapper.delete(Wrappers.<YearProfile>lambdaQuery()
            .eq(YearProfile::getUserId, userId)
            .eq(YearProfile::getYear, year));
    }

    private List<YearProfile> findOwnedYearProfiles(long userId, int fromYear, int toYear) {
        return yearProfileMapper.selectList(Wrappers.<YearProfile>lambdaQuery()
            .eq(YearProfile::getUserId, userId)
            .between(YearProfile::getYear, fromYear, toYear)
            .orderByDesc(YearProfile::getYear));
    }

    private YearProfileVO toYearProfileVO(YearProfile profile) {
        return new YearProfileVO(
            profile.getId(),
            profile.getYear(),
            profile.getTitle(),
            profile.getSummary(),
            profile.getCoverMediaId(),
            profile.getCreatedAt(),
            profile.getUpdatedAt(),
            null,
            null
        );
    }
}
