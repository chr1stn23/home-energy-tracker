package com.chrisdev.device_service.repository;

import com.chrisdev.device_service.entity.Device;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DeviceRepository extends JpaRepository<Device, Long> {
    List<Device> findByIdIn(List<Long> ids);

    List<Device> findByUserId(Long userId);
}
