package com.intellicredit;

import static org.assertj.core.api.Assertions.assertThat;

import com.intellicredit.dto.AuthDtos.AuthResponse;
import com.intellicredit.dto.AuthDtos.LoginRequest;
import com.intellicredit.dto.LoanDtos.CreateLoanRequest;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class LoanIntegrationTest {

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("intellicredit_test")
            .withUsername("test")
            .withPassword("test");

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("apache/kafka:3.9.0"));

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("spring.cache.type", () -> "simple");
    }

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void seededApplicantCanLoginAndSubmitLoan() {
        ResponseEntity<AuthResponse> loginResponse = restTemplate.postForEntity(
                "/api/auth/login",
                new LoginRequest("applicant@intellicredit.ai", "Password123!"),
                AuthResponse.class
        );
        assertThat(loginResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(loginResponse.getBody()).isNotNull();

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(loginResponse.getBody().token());
        headers.setContentType(MediaType.APPLICATION_JSON);

        CreateLoanRequest loanRequest = new CreateLoanRequest(
                new BigDecimal("40000.00"),
                48,
                "SME Expansion",
                new BigDecimal("120000.00"),
                760,
                "Annual revenue $500k, zero defaults."
        );

        ResponseEntity<LoanResponse> created = restTemplate.exchange(
                "/api/loans",
                HttpMethod.POST,
                new HttpEntity<>(loanRequest, headers),
                LoanResponse.class
        );

        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).isNotNull();
        assertThat(created.getBody().loanPurpose()).isEqualTo("SME Expansion");
    }
}
