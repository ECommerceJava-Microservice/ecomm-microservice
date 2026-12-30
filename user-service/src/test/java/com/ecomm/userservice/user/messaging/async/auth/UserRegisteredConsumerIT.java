package com.ecomm.userservice.user.messaging.async.auth;

import com.ecomm.userservice.support.KafkaTestSupport;
import com.ecomm.userservice.support.TestcontainersConfiguration;
import com.ecomm.userservice.user.entity.UserProfile;
import com.ecomm.userservice.user.repository.UserProfileRepository;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class UserRegisteredConsumerIT {

    private static final String TOPIC = "user-registered";
    private static final String DLT = "user-service.user-registered.dlt";

    @Autowired
    private UserProfileRepository userProfileRepository;
    @Autowired
    private KafkaContainer kafkaContainer;

    @Test
    void userRegistered_shouldCreateProfile() throws Exception {
        // given
        UUID userId = UUID.randomUUID();
        String json = """
                {"eventId": "%s", "userId": "%s", "email": "orxan@example.com", "firstName": "Orxan", "lastName": "Qafarov", "occurredAt": "2026-12-04T10:00:00Z"}
                """.formatted(UUID.randomUUID(), userId);

        // when
        KafkaTestSupport.send(kafkaContainer.getBootstrapServers(), TOPIC, userId.toString(), json);

        // then
        await().atMost(Duration.ofSeconds(40)).untilAsserted(() ->
                assertThat(userProfileRepository.findById(userId))
                        .hasValueSatisfying(profile -> {
                            assertThat(profile.getFirstName()).isEqualTo("Orxan");
                            assertThat(profile.getLastName()).isEqualTo("Qafarov");
                        })
        );
    }

    @Test
    void userRegistered_shouldGoToDltAfterRetries_whenUserIdIsNull() throws Exception {
        // given
        String key = "null-user-" + UUID.randomUUID();
        String json = """
                {"eventId": "%s", "userId": null, "firstName": "Orxan", "lastName": "Qafarov"}
                """.formatted(UUID.randomUUID());

        // when
        KafkaTestSupport.send(kafkaContainer.getBootstrapServers(), TOPIC, key, json);

        // then
        try (KafkaConsumer<String, String> consumer = KafkaTestSupport.consumer(kafkaContainer.getBootstrapServers())) {
            consumer.subscribe(List.of(DLT));
            List<ConsumerRecord<String, String>> records = new ArrayList<>();
            await().atMost(Duration.ofSeconds(40)).untilAsserted(() -> {
                KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(1)).forEach(records::add);
                assertThat(records).anyMatch(record -> key.equals(record.key()));
            });
        }
    }
}
