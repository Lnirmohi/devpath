package dev.devpath.platform.outbox;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("devpath.outbox")
public record OutboxProperties(Duration pollInterval, Integer maxAttempts, Integer batchSize) {

    public OutboxProperties {
        pollInterval = pollInterval == null ? Duration.ofSeconds(5) : pollInterval;
        maxAttempts = maxAttempts == null ? 8 : maxAttempts;
        batchSize = batchSize == null ? 50 : batchSize;
    }
}
