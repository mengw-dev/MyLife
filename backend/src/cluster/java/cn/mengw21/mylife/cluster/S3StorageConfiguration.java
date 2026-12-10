package cn.mengw21.mylife.cluster;

import cn.mengw21.mylife.common.storage.PrivateObjectStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mylife.storage.provider", havingValue = "s3")
class S3StorageConfiguration {

    @Bean(destroyMethod = "close")
    S3Client privateS3Client(
        @Value("${mylife.storage.endpoint:}") String endpoint,
        @Value("${mylife.storage.region:us-east-1}") String region,
        @Value("${mylife.storage.path-style:false}") boolean pathStyle
    ) {
        var builder = S3Client.builder().region(Region.of(region)).forcePathStyle(pathStyle)
            .overrideConfiguration(options -> options.apiCallTimeout(Duration.ofMinutes(5))
                .apiCallAttemptTimeout(Duration.ofMinutes(2)));
        if (!endpoint.isBlank()) builder.endpointOverride(URI.create(endpoint));
        return builder.build();
    }

    @Bean
    PrivateObjectStorage privateS3Storage(S3Client client, @Value("${mylife.storage.bucket}") String bucket) {
        return new S3ObjectStorage(client, bucket);
    }

    @Bean
    HealthIndicator privateObjectStore(S3Client client, @Value("${mylife.storage.bucket}") String bucket) {
        return () -> {
            try {
                client.headBucket(request -> request.bucket(bucket)
                    .overrideConfiguration(options -> options.apiCallTimeout(Duration.ofSeconds(3))));
                return Health.up().build();
            } catch (RuntimeException exception) {
                return Health.down().build();
            }
        };
    }
}
