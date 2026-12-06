package dev.devpath.platform.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs the outbox in the worker profile. Tests switch it off and call {@link OutboxProcessor#drain} themselves. */
@Component
@Profile("worker")
@ConditionalOnProperty(name = "devpath.outbox.poller-enabled", havingValue = "true", matchIfMissing = true)
class OutboxPoller {

    private static final Logger log = LoggerFactory.getLogger(OutboxPoller.class);

    private final OutboxProcessor processor;
    private final OutboxProperties properties;

    OutboxPoller(OutboxProcessor processor, OutboxProperties properties) {
        this.processor = processor;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${devpath.outbox.poll-interval:PT5S}")
    void poll() {
        try {
            processor.drain(properties.batchSize());
        } catch (RuntimeException e) {
            log.warn("Outbox poll failed", e);
        }
    }
}
