package com.setabite.backend.hiring.event;

import java.util.UUID;

public record HireRequestCompletedEvent(UUID hireRequestId) {}