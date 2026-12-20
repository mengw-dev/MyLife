package cn.mengw21.mylife.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;

/** Windows 启动器用每次启动独有的停止文件请求正常退出，无需开放管理接口。 */
@Component
@Profile(QuickStartWebConfig.PROFILE)
@ConditionalOnProperty("mylife.stop-file")
public class PortableShutdown {

    private final ConfigurableApplicationContext context;
    private final Path stopFile;

    public PortableShutdown(ConfigurableApplicationContext context,
                            @Value("${mylife.stop-file}") String stopFile) {
        this.context = context;
        this.stopFile = Path.of(stopFile);
    }

    @Scheduled(fixedDelay = 1000)
    public void checkForStopRequest() {
        if (Files.isRegularFile(stopFile)) {
            Thread.ofPlatform().name("mylife-stop").start(context::close);
        }
    }
}
