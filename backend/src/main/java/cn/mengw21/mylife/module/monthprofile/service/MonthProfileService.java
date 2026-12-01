package cn.mengw21.mylife.module.monthprofile.service;

import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.monthprofile.dto.MonthProfileSaveRequest;
import cn.mengw21.mylife.module.monthprofile.mapper.MonthProfileMapper;
import cn.mengw21.mylife.module.monthprofile.vo.MonthProfileVO;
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
    public List<MonthProfileVO> listOwnedTitledProfiles() {
        return mapper.selectOwnedTitledProfiles(CurrentUser.requireUserId());
    }

    @Transactional(rollbackFor = Exception.class)
    public MonthProfileVO save(int year, int month, MonthProfileSaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        String title = request.title() == null ? "" : request.title().strip();
        MonthProfileVO profile = new MonthProfileVO(year, month, title.isEmpty() ? null : title);
        if (profile.title() == null && CurrentUser.getTrialTemplateUserId() == null) {
            mapper.deleteOwnedProfile(userId, year, month);
        } else {
            // 体验账号的空标题也需覆盖模板，否则清除后会再次显示模板原文。
            mapper.upsert(userId, profile);
        }
        return profile;
    }
}
