package com.chrisdev.device_service.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record DeviceBatchRequest(
        @NotEmpty(message = "Ids cannot be empty")
        @Size(max = 500, message = "Max 500 ids allowed")
        List<Long> ids
) {
}
