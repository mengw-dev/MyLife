package cn.mengw21.mylife.module.auth;

import cn.mengw21.mylife.config.CorsConfig;
import cn.mengw21.mylife.module.auth.dto.ChangePasswordRequest;
import cn.mengw21.mylife.module.auth.dto.DeleteAccountRequest;
import cn.mengw21.mylife.module.auth.dto.IssueRecoveryCodeRequest;
import cn.mengw21.mylife.module.auth.dto.LoginRequest;
import cn.mengw21.mylife.module.auth.dto.RegisterRequest;
import cn.mengw21.mylife.module.auth.dto.ResetPasswordRequest;
import cn.mengw21.mylife.module.auth.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfigurationSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class AccountBoundaryTest {

    @Test
    void credentialObjectsDoNotPrintSecretFields() {
        String secret = "example-secret";
        User user = new User();
        user.setPasswordHash(secret);
        for (Object value : List.of(
            user,
            new LoginRequest("tester", secret),
            new RegisterRequest("tester", secret, null, null, secret),
            new IssueRecoveryCodeRequest(secret),
            new ResetPasswordRequest("tester", secret, secret),
            new DeleteAccountRequest(secret),
            new ChangePasswordRequest(secret, secret)
        )) {
            assertFalse(value.toString().contains(secret));
        }
    }

    @Test
    void productionDoesNotRegisterDevelopmentCorsEvenWithMixedProfiles() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("dev", "prod");
            context.register(CorsConfig.class);
            context.refresh();
            assertFalse(context.containsBean("corsConfigurationSource"));
        }
    }

    @Test
    void developmentLimitsCredentialedRequestsToTheViteOrigins() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("dev");
            context.register(CorsConfig.class);
            context.refresh();
            var source = context.getBean(CorsConfigurationSource.class);
            var cors = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/auth/me"));
            assertNotNull(cors);
            assertEquals("http://localhost:5173", cors.checkOrigin("http://localhost:5173"));
            assertNull(cors.checkOrigin("http://localhost:8888"));
            assertNotNull(cors.checkHeaders(List.of("X-MyLife-User-Id")));
        }
    }
}
