package za.co.fraudrisk.velocity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class TransactionActivityRedisListener {

    private static final Logger log = LoggerFactory.getLogger(
            TransactionActivityRedisListener.class);

    private final VelocityRiskService velocityRiskService;

    public TransactionActivityRedisListener(VelocityRiskService velocityRiskService) {
        this.velocityRiskService = velocityRiskService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void indexActivity(TransactionActivityRecordedEvent event) {
        try {
            velocityRiskService.record(event);
        } catch (DataAccessException exception) {
            // PostgreSQL count checks detect and rebuild partial or stale Redis indexes
            // on the next velocity lookup, including after an application restart.
            log.warn(
                    "Could not update the Redis velocity index for transaction {}; "
                            + "the index will be reconciled from PostgreSQL on lookup.",
                    event.transactionId(),
                    exception);
        }
    }
}
