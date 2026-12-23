package com.ecomm.authservice.auth.messaging.async.user;


import com.ecomm.authservice.auth.dto.request.SignupRequest;
import com.ecomm.authservice.auth.repository.UserRepository;
import com.ecomm.authservice.auth.service.AuthService;
import com.ecomm.authservice.support.TestcontainersConfiguration;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class UserRegisteredEventIT {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private KafkaContainer kafkaContainer;

    @Value("${app.kafka.topics.user-registered}")
    private String topic;

    @Test
    void registerUser_shouldPublishUserRegisteredEvent_whenSignupSucceeds() {
        // given
        String email = "kafka-" + UUID.randomUUID() + "@example.com";

        // when
        authService.registerUser(new SignupRequest("Orxan", "Qafarov",email, "Password123", "Password123"));

        // then
        String userId = userRepository.findByEmail(email).orElseThrow().getUserId().toString();

        try (KafkaConsumer<String, String> consumer = createConsumer()) {
            consumer.subscribe(List.of(topic));
            ConsumerRecord<String, String> record = KafkaTestUtils.getSingleRecord(consumer, topic, Duration.ofSeconds(15));
            assertThat(record.key()).isEqualTo(userId);
            assertThat(record.value())
                    .contains(email)
                    .contains(userId)
                    .contains("Orxan")
                    .contains("eventId");
        }
    }
    //        Köməkçi metodlar
    private KafkaConsumer<String, String> createConsumer() {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        return new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer());
    }
}
