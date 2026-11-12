
package za.co.fraudrisk;

import java.util.Collection;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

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

        try (AdminClient adminClient = AdminClient.create(properties)) {

            Collection<Node> brokers = adminClient
                    .describeCluster()
                    .nodes()
                    .get(10, TimeUnit.SECONDS);

            assertFalse(
                    brokers.isEmpty(),
                    "Kafka returned no available brokers"
            );
        }
    }
}
