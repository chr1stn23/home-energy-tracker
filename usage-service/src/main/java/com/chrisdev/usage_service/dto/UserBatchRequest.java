package com.chrisdev.usage_service.dto;

import java.util.List;

public record UserBatchRequest(
        List<Long> ids
) {
}
