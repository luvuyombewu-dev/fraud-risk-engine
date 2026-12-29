package za.co.fraudrisk.messaging.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);

    private final OutboxPublishingService outboxPublishingService;

    public OutboxRelayScheduler(OutboxPublishingService outboxPublishingService) {
        this.outboxPublishingService = outboxPublishingService;
    }

    @Scheduled(
            fixedDelayString = "${fraud-risk.messaging.outbox-poll-delay-ms:1000}",
            initialDelayString = "${fraud-risk.messaging.outbox-initial-delay-ms:5000}")
    public void publishPendingEvents() {
        try {
            outboxPublishingService.publishPendingBatch();
        } catch (RuntimeException exception) {
            log.error("The transaction outbox relay failed; it will retry on its next poll.",
                    exception);
        }
    }
}
