package cn.mengw21.mylife.cluster;

import cn.mengw21.mylife.security.LoginUser;
import cn.mengw21.mylife.security.SessionPrincipalIndex;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.FlushMode;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.session.data.redis.config.ConfigureRedisAction;
import org.springframework.session.data.redis.config.annotation.web.http.EnableRedisIndexedHttpSession;
import org.springframework.session.security.SpringSessionBackedSessionRegistry;
import org.springframework.session.web.http.DefaultCookieSerializer;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mylife.cluster.enabled", havingValue = "true")
@EnableRedisIndexedHttpSession(redisNamespace = "${spring.session.redis.namespace:mylife:sessions}",
    flushMode = FlushMode.IMMEDIATE)
public class SharedSessionConfiguration {

    @Bean
    SessionRegistry sharedSessionRegistry(RedisIndexedSessionRepository repository) {
        return new SpringSessionBackedSessionRegistry<>(repository) {
            @Override
            protected String name(Object principal) {
                return principal instanceof LoginUser user ? user.getId().toString() : super.name(principal);
            }
        };
    }

    @Bean
    SessionPrincipalIndex redisSessionPrincipalIndex() {
        return (session, id) -> session.setAttribute(
            FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME, Long.toString(id));
    }

    @Bean
    static ConfigureRedisAction configureRedisAction() {
        return ConfigureRedisAction.NO_OP;
    }

    @Bean
    DefaultCookieSerializer myLifeSessionCookie(@Value("${server.servlet.session.cookie.secure:false}") boolean secure) {
        var cookie = new DefaultCookieSerializer();
        cookie.setCookieName("MYLIFE_SESSION");
        cookie.setCookiePath("/");
        cookie.setSameSite("Lax");
        cookie.setUseSecureCookie(secure);
        cookie.setUseHttpOnlyCookie(true);
        return cookie;
    }
}
