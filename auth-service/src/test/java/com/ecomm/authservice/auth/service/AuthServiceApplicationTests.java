package com.ecomm.authservice.auth.service;

import com.ecomm.authservice.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
public class AuthServiceApplicationTests {

    @Test
    void contextLoads() {

    }
}
