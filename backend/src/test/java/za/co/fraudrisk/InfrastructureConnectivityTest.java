package za.co.fraudrisk;

import java.util.Collection;
import java.util.Properties;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.common.Node;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@SpringBootTest
class InfrastructureConnectivityTest {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Value("${spring.kafka.bootstrap-servers}")
    private String kafkaBootstrapServers;

    @Test
    void shouldConnectToRedis() {

        String response = redisTemplate.execute(
                (RedisCallback<String>) connection -> connection.ping()
        );

        assertEquals("PONG", response);
    }

    @Test
    void shouldConnectToKafka() throws Exception {

        Properties properties = new Properties();

        properties.put(
                AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafkaBootstrapServers
        );

        properties.put(
                AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG,
                "5000"
        );

        properties.put(
                AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG,
                "5000"
        );

        try (AdminClient adminClient = AdminClient.create(properties)) {

            long deadline = System.nanoTime()
                    + TimeUnit.SECONDS.toNanos(30);

            Throwable lastFailure = null;

            while (System.nanoTime() < deadline) {

                try {

                    Collection<Node> brokers = adminClient
                            .describeCluster()
                            .nodes()
                            .get(5, TimeUnit.SECONDS);

                    if (!brokers.isEmpty()) {
                        return;
                    }

                    lastFailure = new IllegalStateException(
                            "Kafka returned no available brokers."
                    );

                } catch (ExecutionException | TimeoutException exception) {

                    lastFailure = exception;
                }

                Thread.sleep(500);
            }

            throw new AssertionError(
                    "Kafka did not return broker metadata within 30 seconds. "
                            + "Bootstrap server: " + kafkaBootstrapServers,
                    lastFailure
            );
        }
    }
}
