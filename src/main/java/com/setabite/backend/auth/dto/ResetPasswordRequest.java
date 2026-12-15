package com.setabite.backend.auth.dto;

import com.setabite.backend.common.validation.StrongPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ResetPasswordRequest {

    @NotBlank(message = "Email daalo")
    @Email(message = "Valid email daalo")
    @Size(max = 254)
    private String email;

    @NotBlank(message = "OTP daalo")
    @Pattern(regexp = "^\\d{6}$", message = "6 digit ka OTP daalo")
    private String otp;

    @NotBlank(message = "Naya password daalo")
    @StrongPassword
    private String newPassword;
}