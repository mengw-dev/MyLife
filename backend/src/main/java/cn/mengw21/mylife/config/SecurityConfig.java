package cn.mengw21.mylife.config;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.module.auth.service.LoginSessionService;
import cn.mengw21.mylife.module.trial.security.TrialSessionFilter;
import cn.mengw21.mylife.module.trial.service.TrialLifecycleService;
import cn.mengw21.mylife.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.ConcurrentSessionControlAuthenticationStrategy;
import org.springframework.security.web.authentication.session.RegisterSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.session.HttpSessionEventPublisher;

import java.util.List;

/** 会话认证和 CSRF 校验。 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${mylife.maximum-sessions:5}")
    private int maximumSessions;

    private static final String[] PUBLIC_PATHS = {
        "/actuator/health",
        "/error",
        "/favicon.ico",
        "/api/v1/auth/csrf",
        "/api/v1/auth/register",
        "/api/v1/auth/registration",
        "/api/v1/auth/login",
        "/api/v1/auth/password/reset",
        // OpenAPI / Swagger UI（接口契约页面，只读）
        "/v3/api-docs/**",
        "/swagger-ui/**",
        "/swagger-ui.html"
    };

    @Bean
    public SecurityFilterChain filterChain(
        HttpSecurity http,
        Environment environment,
        SecurityContextRepository securityContextRepository,
        SessionRegistry sessionRegistry,
        CookieCsrfTokenRepository csrfTokens,
        TrialLifecycleService trialLifecycleService,
        LoginSessionService loginSessionService
    ) throws Exception {
        if (environment.acceptsProfiles(Profiles.of(QuickStartWebConfig.PROFILE))) {
            http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, QuickStartWebConfig.PAGES).permitAll()
                .requestMatchers(HttpMethod.GET, "/index.html", "/assets/**", "/mylife.svg",
                    "/noto-sans-sc-LICENSE.txt").permitAll());
        }
        http
            // 本地开发使用 CorsConfig；生产没有任何跨域白名单。
            .cors(Customizer.withDefaults())

            // CSRF：Cookie 模式（前端从 XSRF-TOKEN Cookie 取值，放到 X-XSRF-TOKEN 请求头）
            .csrf(csrf -> csrf
                .csrfTokenRepository(csrfTokens)
                .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
            )

            // 不使用默认的 formLogin / httpBasic — 全部返回 JSON
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)

            // 认证信息持久化到 Session（登录接口手动写 SecurityContext 时用同一 repository）
            .securityContext(sc -> sc.securityContextRepository(securityContextRepository))

            // 保留会话失效检查，允许多个设备使用同一账号。
            .sessionManagement(session -> {
                session.maximumSessions(maximumSessions).sessionRegistry(sessionRegistry)
                    .expiredSessionStrategy(event -> writeSecurityErrorResponse(event.getResponse(), 401,
                        ApiResponse.UNAUTHORIZED, "会话已失效，请重新登录"));
            })

            .addFilterBefore((request, response, chain) -> {
                if (!loginSessionService.isSessionVersionCurrent(SecurityContextHolder.getContext().getAuthentication())) {
                    loginSessionService.endLoginSession((HttpServletRequest) request, (HttpServletResponse) response);
                    writeSecurityErrorResponse((HttpServletResponse) response, 401,
                        ApiResponse.UNAUTHORIZED, "会话已失效，请重新登录");
                    return;
                }
                chain.doFilter(request, response);
            }, AuthorizationFilter.class)

            // 只比对页面捕获的账号提示；身份和权限始终由会话决定。
            .addFilterBefore((request, response, chain) -> {
                var httpRequest = (HttpServletRequest) request;
                String expected = httpRequest.getHeader("X-MyLife-User-Id");
                Long actual = CurrentUser.getUserId();
                if (expected != null && actual != null && !actual.toString().equals(expected)) {
                    writeSecurityErrorResponse((HttpServletResponse) response, 409,
                        ApiResponse.SESSION_USER_CHANGED, "登录账号已切换，请重新打开页面");
                    return;
                }
                chain.doFilter(request, response);
            }, AuthorizationFilter.class)

            .addFilterBefore(
                new TrialSessionFilter(trialLifecycleService, loginSessionService),
                AuthorizationFilter.class
            )

            // 请求授权
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(PUBLIC_PATHS).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/trial/templates").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/trial/session").permitAll()
                .anyRequest().authenticated()
            )

            // 异常：401 / 403 统一 JSON
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) ->
                    writeSecurityErrorResponse(
                        response,
                        HttpStatus.UNAUTHORIZED.value(),
                        ApiResponse.UNAUTHORIZED,
                        "未登录或登录已过期"
                    ))
                .accessDeniedHandler((request, response, exception) -> {
                    if (exception instanceof CsrfException) {
                        writeSecurityErrorResponse(response, 403, ApiResponse.CSRF_INVALID, "安全令牌已失效，请重试");
                    } else {
                        writeSecurityErrorResponse(response, 403, ApiResponse.FORBIDDEN, "没有访问权限");
                    }
                })
            );

        return http.build();
    }

    @Bean
    public CookieCsrfTokenRepository csrfTokens() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    @Bean
    public SessionAuthenticationStrategy sessionAuthenticationStrategy(
        SessionRegistry registry,
        CookieCsrfTokenRepository csrfTokens
    ) {
        var concurrency = new ConcurrentSessionControlAuthenticationStrategy(registry);
        concurrency.setMaximumSessions(maximumSessions);
        var csrf = new CsrfAuthenticationStrategy(csrfTokens);
        csrf.setRequestHandler(new CsrfTokenRequestAttributeHandler());
        return new CompositeSessionAuthenticationStrategy(List.of(
            concurrency, new ChangeSessionIdAuthenticationStrategy(),
            new RegisterSessionAuthenticationStrategy(registry), csrf));
    }

    /**
     * 认证管理器：DaoAuthenticationProvider 组合我们的 UserDetailsService 与 BCrypt
     */
    @Bean
    public AuthenticationManager authenticationManager(
        UserDetailsService userDetailsService,
        PasswordEncoder passwordEncoder
    ) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    /**
     * SecurityContext 存储方式 —— Session。
     * 登录接口手动完成认证后，要用它把 SecurityContext 写入 Session，
     * Spring Security 6 不再自动保存。
     */
    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    /**
     * 会话注册表用于统计和撤销当前实例上的会话。
     */
    @Bean
    @ConditionalOnProperty(name = "mylife.cluster.enabled", havingValue = "false", matchIfMissing = true)
    public SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    /**
     * 让 HttpSession 事件发布到 Spring，SessionRegistry 才能感知会话销毁
     */
    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    /**
     * BCrypt 密码编码器 — 注册加密、登录校验统一使用
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static void writeSecurityErrorResponse(
        HttpServletResponse response,
        int httpStatus,
        int code,
        String message
    ) throws java.io.IOException {
        response.setStatus(httpStatus);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":" + code + ",\"message\":\"" + message + "\",\"data\":null}");
    }
}
