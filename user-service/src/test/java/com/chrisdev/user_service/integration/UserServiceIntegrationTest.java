package com.chrisdev.user_service.integration;

import com.chrisdev.user_service.dto.UserDto;
import com.chrisdev.user_service.entity.User;
import com.chrisdev.user_service.exception.ErrorResponse;
import com.chrisdev.user_service.repository.UserRepository;
import com.chrisdev.user_service.testsupport.MySqlTestContainersBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@AutoConfigureTestRestTemplate
@ActiveProfiles("test")
public class UserServiceIntegrationTest extends MySqlTestContainersBase {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Test
    void createUser_viaRestApi_persistsAndReturnsUser() {
        UserDto request = UserDto.builder()
                .name("Chris")
                .surname("Dev")
                .email("lvchristian20@gmail.com")
                .address("123 Example St")
                .alerting(true)
                .energyAlertingThreshold(2000.0)
                .build();

        ResponseEntity<UserDto> response =
                restTemplate.postForEntity("/api/v1/users", request, UserDto.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isNotNull();
        assertThat(response.getBody().name()).isEqualTo("Chris");
        assertThat(response.getBody().surname()).isEqualTo("Dev");
        assertThat(response.getBody().address()).isEqualTo("123 Example St");
        assertThat(response.getBody().email()).isEqualTo("lvchristian20@gmail.com");
        assertThat(response.getBody().alerting()).isTrue();
        assertThat(response.getBody().energyAlertingThreshold()).isEqualTo(2000.0);

        ResponseEntity<UserDto> loaded =
                restTemplate.getForEntity(
                        "/api/v1/users/{id}", UserDto.class, response.getBody().id());
        assertThat(loaded.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(loaded.getBody()).isNotNull();
        assertThat(loaded.getBody().id()).isEqualTo(response.getBody().id());
        assertThat(loaded.getBody().email()).isEqualTo(response.getBody().email());
    }

    @Test
    void updateUser_viaRestApi_persistsChanges() {
        UserDto createRequest = UserDto.builder()
                .name("Miguel")
                .surname("Dev")
                .email("miguel.dev@example.com")
                .address("456 Example St")
                .alerting(true)
                .energyAlertingThreshold(1500.0)
                .build();

        ResponseEntity<UserDto> created =
                restTemplate.postForEntity("/api/v1/users", createRequest, UserDto.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).isNotNull();
        Long id = created.getBody().id();

        UserDto updateRequest = UserDto.builder()
                .id(id)
                .name("Michael")
                .surname("Code")
                .email("michael.code@example.com")
                .address("789 Example St")
                .alerting(false)
                .energyAlertingThreshold(1800.0)
                .build();

        ResponseEntity<UserDto> updateResponse = restTemplate.exchange(
                "/api/v1/users/{id}",
                HttpMethod.PUT,
                new HttpEntity<>(updateRequest),
                UserDto.class,
                id
        );

        assertThat(updateResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(updateResponse.getBody()).isNotNull();
        assertThat(updateResponse.getBody().name()).isEqualTo("Michael");

        ResponseEntity<UserDto> loaded = restTemplate.getForEntity(
                "/api/v1/users/{id}", UserDto.class, id);
        assertThat(loaded.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(loaded.getBody()).isNotNull();
        assertThat(loaded.getBody().name()).isEqualTo(updateRequest.name());
        assertThat(loaded.getBody().address()).isEqualTo(updateRequest.address());
        assertThat(loaded.getBody().alerting()).isFalse();
        assertThat(loaded.getBody().energyAlertingThreshold()).isEqualTo(updateRequest.energyAlertingThreshold());
    }

    @Test
    void deleteUser_viaRestApi_removesUser() {
        UserDto createRequest = UserDto.builder()
                .name("John")
                .surname("Doe")
                .email("john.doe@example.com")
                .address("101 Main St")
                .alerting(true)
                .energyAlertingThreshold(1200.0)
                .build();

        ResponseEntity<UserDto> created = restTemplate.postForEntity("/api/v1/users", createRequest, UserDto.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).isNotNull();
        Long id = created.getBody().id();

        ResponseEntity<Void> deleteResponse = restTemplate.exchange(
                "/api/v1/users/{id}",
                HttpMethod.DELETE,
                null,
                Void.class,
                id
        );

        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<ErrorResponse> response = restTemplate.exchange(
                "/api/v1/users/{id}",
                HttpMethod.GET,
                null,
                ErrorResponse.class,
                id
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(404);
        assertThat(response.getBody().error()).isEqualTo("Not Found");
        assertThat(response.getBody().message()).isEqualTo("User not found with id: " + id);
        assertThat(response.getBody().path()).isEqualTo("/api/v1/users/" + id);
    }

    @Test
    void existsUser_viaRestApi_returnsOkWhenUserExists() {
        User saved = userRepository.save(User.builder()
                .name("Chris")
                .surname("Dev")
                .email("exists@example.com")
                .address("123 Example St")
                .alerting(true)
                .energyAlertingThreshold(1000.0)
                .build());

        ResponseEntity<Void> response = restTemplate.getForEntity(
                "/api/v1/users/{id}/exists",
                Void.class,
                saved.getId()
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void existsUser_viaRestApi_returnsNotFoundWhenUserDoesNotExist() {
        ResponseEntity<Void> response = restTemplate.getForEntity(
                "/api/v1/users/{id}/exists",
                Void.class,
                Long.MAX_VALUE
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void saveUser_viaRepository_roundTripsThroughMySql() {
        User saved = userRepository.save(User.builder()
                .name("Tom")
                .surname("Dev")
                .email("tom@example.com")
                .address("123 Example St")
                .alerting(false)
                .energyAlertingThreshold(900.0)
                .build());

        assertThat(saved.getId()).isNotNull();

        User fromDb = userRepository.findById(saved.getId()).orElseThrow();
        assertThat(fromDb.getEmail()).isEqualTo("tom@example.com");
        assertThat(fromDb.getAddress()).isEqualTo("123 Example St");
        assertThat(fromDb.isAlerting()).isFalse();
        assertThat(fromDb.getEnergyAlertingThreshold()).isEqualTo(900.0);
    }
}
