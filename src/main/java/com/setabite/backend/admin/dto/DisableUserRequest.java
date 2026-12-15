package com.setabite.backend.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DisableUserRequest {

    @NotBlank(message = "Reason daalo")
    @Size(min = 3, max = 255, message = "Reason 3 se 255 characters ka ho")
    private String reason;
}