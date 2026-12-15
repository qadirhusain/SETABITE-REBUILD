package com.setabite.backend.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoginRequest {

    @NotBlank(message = "Email daalo")
    @Email(message = "Valid email daalo")
    @Size(max = 254)
    private String email;

    @NotBlank(message = "Password daalo")
    @Size(max = 128, message = "Password bahut lamba hai")
    private String password;
}