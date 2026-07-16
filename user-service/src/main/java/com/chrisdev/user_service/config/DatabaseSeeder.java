package com.chrisdev.user_service.config;

import com.chrisdev.user_service.entity.User;
import com.chrisdev.user_service.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
@RequiredArgsConstructor
@Slf4j
public class DatabaseSeeder implements CommandLineRunner {

    private static final int NUMBER_OF_USERS = 10;

    private final UserRepository userRepository;

    @Override
    public void run(String @NonNull ... args) {

        if (userRepository.count() > 0) {
            return;
        }

        for (int i = 0; i < NUMBER_OF_USERS; i++) {
            userRepository.save(
                    User.builder()
                            .name("User" + (i + 1))
                            .surname("Surname" + (i + 1))
                            .email("user" + (i + 1) + "@email.com")
                            .address((i + 1) + " Example Street")
                            .alerting(i % 2 == 0)
                            .energyAlertingThreshold(1000.0 + i)
                            .build()
            );
        }

        log.info("Database seeded successfully.");
    }
}
