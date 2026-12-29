package za.co.fraudrisk;

import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

@SpringBootTest
class KafkaMessageRoundTripTest {

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Value("${spring.kafka.bootstrap-servers}")
    private String kafkaBootstrapServers;

    @Test
    void publishesAndConsumesMessageUsingSpringKafkaProducer() throws Exception {
        String topic = "fraud-risk-engine-round-trip-" + UUID.randomUUID();
        String groupId = "fraud-risk-engine-round-trip-" + UUID.randomUUID();
        String key = UUID.randomUUID().toString();
        String message = "spring-kafka-round-trip-" + UUID.randomUUID();

        Properties adminProperties = new Properties();
        adminProperties.put(
                AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafkaBootstrapServers);

        try (AdminClient adminClient = AdminClient.create(adminProperties)) {
            adminClient.createTopics(List.of(new NewTopic(topic, 1, (short) 1)))
                    .all()
                    .get(30, TimeUnit.SECONDS);

            Properties consumerProperties = new Properties();
            consumerProperties.put(
                    ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                    kafkaBootstrapServers);
            consumerProperties.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
            consumerProperties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
            consumerProperties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
            consumerProperties.put(
                    ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                    StringDeserializer.class);
            consumerProperties.put(
                    ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                    StringDeserializer.class);

            try (KafkaConsumer<String, String> consumer =
                    new KafkaConsumer<>(consumerProperties)) {
                consumer.subscribe(List.of(topic));
                consumer.poll(Duration.ofMillis(500));

                kafkaTemplate.send(topic, key, message)
                        .get(10, TimeUnit.SECONDS);

                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
                while (System.nanoTime() < deadline) {
                    ConsumerRecords<String, String> records =
                            consumer.poll(Duration.ofMillis(500));
                    for (ConsumerRecord<String, String> record : records) {
                        if (key.equals(record.key())) {
                            assertEquals(message, record.value());
                            return;
                        }
                    }
                }

                fail("Spring Kafka producer message was not received within 15 seconds.");
            } finally {
                try {
                    adminClient.deleteTopics(List.of(topic))
                            .all()
                            .get(10, TimeUnit.SECONDS);
                } catch (Exception ignored) {
                    // The unique test topic can be removed by broker cleanup if deletion fails.
                }
            }
        }
    }
}
