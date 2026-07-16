package com.chrisdev.user_service.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UserBatchRequest(
        @NotEmpty(message = "Ids cannot be empty")
        @Size(max = 500, message = "Max 500 ids allowed")
        List<Long> ids
) {
}
