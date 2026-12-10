package cn.mengw21.mylife.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
class ApiRequestLoggingFilter extends OncePerRequestFilter {
    private final String instanceId;

    ApiRequestLoggingFilter(@Value("${mylife.instance-id:${HOSTNAME:local}}") String instanceId) {
        this.instanceId = instanceId.matches("[A-Za-z0-9._-]{1,64}") ? instanceId : "local";
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + "/api/");
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain chain
    ) throws ServletException, IOException {
        String requestId = UUID.randomUUID().toString();
        long startedAt = System.nanoTime();
        boolean failed = false;
        response.setHeader("X-Request-Id", requestId);
        try {
            chain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException exception) {
            failed = true;
            throw exception;
        } finally {
            var pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            int status = failed && !response.isCommitted() ? 500 : response.getStatus();
            log.info("api_request requestId={} instanceId={} method={} route={} status={} durationMs={}",
                requestId, instanceId, request.getMethod(), pattern == null ? "unmapped" : pattern,
                status, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt));
        }
    }
}
