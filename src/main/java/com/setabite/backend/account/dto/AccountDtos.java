package com.setabite.backend.account.dto;

import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class AccountDtos {

    private AccountDtos() {
    }

    /** Password wale account: password. Google-only account: googleIdToken. */
    public record DeletionRequest(@Size(max = 200) String password, @Size(max = 4096) String googleIdToken) {
    }

    public record Blocker(String code, String message) {
    }

    public record DeletionStatus(boolean requested, Instant requestedAt, Instant earliestDeletionAt,
                                 List<Blocker> blockers) {
    }
}