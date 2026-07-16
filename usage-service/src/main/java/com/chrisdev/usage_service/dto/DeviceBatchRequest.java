package com.chrisdev.usage_service.dto;

import java.util.List;

public record DeviceBatchRequest(
        List<Long> ids
) {
}
