package com.setabite.backend.auth.dto;

import com.setabite.backend.auth.enums.SignupRole;
import com.setabite.backend.common.validation.StrongPassword;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RegisterRequest {

    @NotBlank(message = "Naam daalo")
    @Size(max = 100, message = "Naam 100 characters se chhota rakho")
    private String fullName;

    @NotBlank(message = "Email daalo")
    @Email(message = "Valid email daalo")
    @Size(max = 254)
    private String email;

    @NotBlank(message = "Mobile number daalo")
    @Pattern(regexp = "^[6-9]\\d{9}$", message = "10 digit ka valid mobile number daalo")
    private String phone;

    @NotBlank(message = "Password daalo")
    @StrongPassword
    private String password;

    @NotNull(message = "Role chuno (SHOPKEEPER ya INFLUENCER)")
    private SignupRole role;

    @NotBlank(message = "City daalo")
    @Size(max = 100)
    private String city;

    @NotBlank(message = "State chuno")
    @Size(max = 100)
    private String state;

    @AssertTrue(message = "Terms aur Privacy Policy accept karna zaroori hai")
    private boolean termsAccepted;

    @AssertTrue(message = "18 saal ya usse zyada umar confirm karo")
    private boolean adultConfirmed;
}