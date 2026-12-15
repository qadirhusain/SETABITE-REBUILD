package com.setabite.backend.auth.dto;

import com.setabite.backend.auth.enums.SignupRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class GoogleSignupRequest {

    @NotBlank(message = "Google token daalo")
    @Size(max = 4096, message = "Google token galat hai")
    private String idToken;

    @NotNull(message = "Role chuno (SHOPKEEPER ya INFLUENCER)")
    private SignupRole role;

    @NotBlank(message = "City daalo")
    @Size(max = 100)
    private String city;

    @NotBlank(message = "Mobile number daalo")
    @Pattern(regexp = "^[6-9]\\d{9}$", message = "10 digit ka valid mobile number daalo")
    private String phone;
}