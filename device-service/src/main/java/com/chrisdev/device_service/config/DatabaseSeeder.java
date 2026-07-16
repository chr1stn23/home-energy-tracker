package com.chrisdev.device_service.config;

import com.chrisdev.device_service.entity.Device;
import com.chrisdev.device_service.model.DeviceType;
import com.chrisdev.device_service.repository.DeviceRepository;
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

    public static final int NUMBER_OF_DEVICES = 200;
    public static final int USERS = 10;

    private final DeviceRepository deviceRepository;

    @Override
    public void run(String @NonNull ... args) {
        if (deviceRepository.count() > 0) {
            return;
        }

        for (int i = 0; i < NUMBER_OF_DEVICES; i++) {
            var device = Device.builder()
                    .name("Device" + (i + 1))
                    .type(DeviceType.values()[i % DeviceType.values().length])
                    .location("Location" + ((i % 3) + 1))
                    .userId((long) ((i % USERS) + 1))
                    .build();
            deviceRepository.save(device);
        }

        log.info("Devices Repository has been populated");
    }
}
