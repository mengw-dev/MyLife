package cn.mengw21.mylife.module.trial.controller;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.module.auth.vo.UserVO;
import cn.mengw21.mylife.module.trial.dto.StartTrialRequest;
import cn.mengw21.mylife.module.trial.service.TrialLoginService;
import cn.mengw21.mylife.module.trial.service.TrialTemplateService;
import cn.mengw21.mylife.module.trial.vo.TrialTemplatesVO;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trial")
@RequiredArgsConstructor
public class TrialController {

    private final TrialTemplateService templates;
    private final TrialLoginService trialLoginService;

    @SecurityRequirements
    @GetMapping("/templates")
    public ApiResponse<TrialTemplatesVO> listTemplates() {
        return ApiResponse.success(templates.listAvailableTemplates());
    }

    @SecurityRequirements
    @PostMapping("/session")
    public ApiResponse<UserVO> startTrial(
        @Valid @RequestBody(required = false) StartTrialRequest request,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        String templateKey = request == null ? null : request.templateKey();
        return ApiResponse.success(trialLoginService.startTrial(templateKey, httpRequest, httpResponse));
    }
}
