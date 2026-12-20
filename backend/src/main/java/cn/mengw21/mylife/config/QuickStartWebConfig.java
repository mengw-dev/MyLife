package cn.mengw21.mylife.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 本机一键版由同一端口提供 Vue 页面与 API。仅前端路由可以回退到首页。 */
@Configuration
@Profile(QuickStartWebConfig.PROFILE)
public class QuickStartWebConfig implements WebMvcConfigurer {

    static final String PROFILE = "quickstart & !prod";
    static final String[] PAGES = {
        "/", "/login", "/register", "/recover-password", "/privacy",
        "/timeline/**", "/account/**", "/search/**", "/manage/**"
    };

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        for (String route : PAGES) {
            registry.addViewController(route).setViewName("forward:/index.html");
        }
    }
}
