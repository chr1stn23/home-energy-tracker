package com.chrisdev.device_service.service;

import com.chrisdev.device_service.client.UserClient;
import com.chrisdev.device_service.dto.DeviceDto;
import com.chrisdev.device_service.entity.Device;
import com.chrisdev.device_service.exception.DeviceNotFoundException;
import com.chrisdev.device_service.exception.UserNotFoundException;
import com.chrisdev.device_service.repository.DeviceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DeviceService {

    private final DeviceRepository deviceRepository;
    private final UserClient userClient;

    public DeviceDto getDeviceById(Long id) {
        Device device = deviceRepository.findById(id)
                .orElseThrow(() -> new DeviceNotFoundException("Device not found with id: " + id));
        return toDto(device);
    }

    public List<DeviceDto> getDevicesByIds(List<Long> ids) {
        return deviceRepository.findByIdIn(ids).stream()
                .map(this::toDto)
                .toList();
    }

    public DeviceDto createDevice(DeviceDto input) {
        validateUserExists(input.userId());

        Device device = Device.builder()
                .name(input.name())
                .type(input.type())
                .location(input.location())
                .userId(input.userId())
                .build();

        Device savedDevice = deviceRepository.save(device);
        return toDto(savedDevice);
    }

    public DeviceDto updateDevice(Long id, DeviceDto input) {
        Device existing = deviceRepository.findById(id)
                .orElseThrow(() -> new DeviceNotFoundException("Device not found with id: " + id));

        validateUserExists(input.userId());

        existing.setName(input.name());
        existing.setType(input.type());
        existing.setLocation(input.location());
        existing.setUserId(input.userId());

        final Device updated = deviceRepository.save(existing);
        return toDto(updated);
    }

    public void deleteDevice(Long id) {
        if (!deviceRepository.existsById(id)) {
            throw new DeviceNotFoundException("Device not found with id: " + id);
        }
        deviceRepository.deleteById(id);
    }

    public List<DeviceDto> getAllDevicesByUserId(Long userId) {
        List<Device> devices = deviceRepository.findByUserId(userId);
        return devices.stream()
                .map(this::toDto)
                .toList();
    }

    private DeviceDto toDto(Device device) {
        return new DeviceDto(
                device.getId(),
                device.getName(),
                device.getType(),
                device.getLocation(),
                device.getUserId()
        );
    }

    private void validateUserExists(Long userId) {
        if (!userClient.existsById(userId)) {
            throw new UserNotFoundException(
                    "User not found with id: " + userId);
        }
    }

}
