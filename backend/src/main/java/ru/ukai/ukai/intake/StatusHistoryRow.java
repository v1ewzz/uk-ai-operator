package ru.ukai.ukai.intake;

import java.time.OffsetDateTime;
import java.util.UUID;

public record StatusHistoryRow(UUID requestId, String status, String comment, String actor,
                               OffsetDateTime createdAt) {
}
