package com.chrisdev.user_service.service;

import com.chrisdev.user_service.dto.UserDto;
import com.chrisdev.user_service.entity.User;
import com.chrisdev.user_service.exception.UserNotFoundException;
import com.chrisdev.user_service.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    public UserDto createUser(UserDto input) {
        final User createdUser = User.builder()
                .name(input.name())
                .surname(input.surname())
                .email(input.email())
                .address(input.address())
                .alerting(input.alerting())
                .energyAlertingThreshold(input.energyAlertingThreshold())
                .build();

        User saved = userRepository.save(createdUser);
        return toDto(saved);
    }

    public UserDto getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("User not found with id: " + id));
        return toDto(user);
    }

    public List<UserDto> getUsersByIds(List<Long> ids) {
        return userRepository.findByIdIn(ids).stream()
                .map(this::toDto)
                .toList();
    }

    public UserDto updateUser(Long id, UserDto input) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("User not found with id: " + id));

        user.setName(input.name());
        user.setSurname(input.surname());
        user.setEmail(input.email());
        user.setAddress(input.address());
        user.setAlerting(input.alerting());
        user.setEnergyAlertingThreshold(input.energyAlertingThreshold());

        final User updated = userRepository.save(user);
        return toDto(updated);
    }

    public void deleteUser(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("User not found with id: " + id));
        userRepository.delete(user);
    }

    public boolean existsById(Long id) {
        return userRepository.existsById(id);
    }

    private UserDto toDto(User user) {
        return new UserDto(
                user.getId(),
                user.getName(),
                user.getSurname(),
                user.getEmail(),
                user.getAddress(),
                user.isAlerting(),
                user.getEnergyAlertingThreshold()
        );
    }
}
