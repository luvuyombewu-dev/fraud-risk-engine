package za.co.fraudrisk.messaging.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import za.co.fraudrisk.messaging.application.TransactionCreatedEvent;

@Configuration
@EnableKafka
public class KafkaMessagingConfiguration {

    private static final int TOPIC_PARTITIONS = 1;

    @Bean
    NewTopic transactionCreatedTopic() {
        return TopicBuilder.name(TransactionCreatedEvent.TOPIC)
                .partitions(TOPIC_PARTITIONS)
                .replicas(1)
                .build();
    }

    @Bean
    NewTopic transactionCreatedDeadLetterTopic() {
        return TopicBuilder.name(TransactionCreatedEvent.DEAD_LETTER_TOPIC)
                .partitions(TOPIC_PARTITIONS)
                .replicas(1)
                .build();
    }

    @Bean
    DefaultErrorHandler kafkaListenerErrorHandler(
            KafkaTemplate<String, String> kafkaTemplate) {

        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, exception) -> new TopicPartition(
                        TransactionCreatedEvent.DEAD_LETTER_TOPIC,
                        record.partition()));
        recoverer.setFailIfSendResultIsError(true);

        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 5L));
    }
}
