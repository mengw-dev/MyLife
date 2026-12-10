package cn.mengw21.mylife.module.monthprofile.service;

import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.monthprofile.dto.MonthProfileSaveRequest;
import cn.mengw21.mylife.module.monthprofile.mapper.MonthProfileMapper;
import cn.mengw21.mylife.module.monthprofile.vo.MonthProfileVO;
import cn.mengw21.mylife.module.review.ReviewRevisions;
import cn.mengw21.mylife.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class MonthProfileService {

    private final MonthProfileMapper mapper;
    private final AccountWriteLock accountWriteLock;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final ReviewRevisions revisions;

    @Transactional(readOnly = true)
    public Map<Integer, MonthProfileVO> listVisibleTimelineProfiles(int year) {
        Map<Integer, MonthProfileVO> profiles = new HashMap<>();
        Long templateUserId = CurrentUser.getTrialTemplateUserId();
        if (templateUserId != null) {
            mapper.selectTemplateProfiles(templateUserId, year)
                .forEach(profile -> profiles.put(profile.month(), profile));
        }
        mapper.selectOwnedProfiles(CurrentUser.requireUserId(), year)
            .forEach(profile -> profiles.put(profile.month(), profile));
        return profiles;
    }

    @Transactional(readOnly = true)
    public MonthProfileVO getVisibleProfile(int year, int month) {
        return listVisibleTimelineProfiles(year)
            .getOrDefault(month, new MonthProfileVO(year, month, null, null, null))
            .withVersion(revisions.get(CurrentUser.requireUserId(), year, month));
    }

    @Transactional(readOnly = true)
    public List<MonthProfileVO> listOwnedNonEmptyProfiles() {
        return mapper.selectOwnedNonEmptyProfiles(CurrentUser.requireUserId());
    }

    @Transactional(rollbackFor = Exception.class)
    public MonthProfileVO save(int year, int month, MonthProfileSaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        MonthProfileVO existing = getVisibleProfile(year, month);
        long version = revisions.advance(userId, year, month, request.getExpectedVersion());
        String title = normalizeText(request.getTitle());
        String summary = request.isSummarySpecified() ? normalizeText(request.getSummary()) : existing.summary();
        Long coverMediaId = request.isCoverMediaIdSpecified() ? request.getCoverMediaId() : existing.coverMediaId();
        mediaOwnershipGuard.lockOwnedMediaFileIfPresent(userId, coverMediaId);
        MonthProfileVO profile = new MonthProfileVO(year, month, title, summary, coverMediaId);
        if (title == null && summary == null && coverMediaId == null && CurrentUser.getTrialTemplateUserId() == null) {
            mapper.deleteOwnedProfile(userId, year, month);
        } else {
            // 体验账号保留空行以覆盖模板标题。
            mapper.upsert(userId, profile);
        }
        return profile.withVersion(version);
    }

    private String normalizeText(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
