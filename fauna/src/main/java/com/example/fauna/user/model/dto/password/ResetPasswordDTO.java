package com.example.fauna.user.model.dto.password;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ResetPasswordDTO {
    @Size(min = 6, max = 6, message = "OTP must be exactly 6 numbers.")
    private String otp;

    @Email(message = "Invalid email format.")
    @NotBlank(message = "Email is required.")
    @Size(max = 100, message = "Email must not exceed 100 characters.")
    private String email;


    @NotBlank(message = "Password is required.")
    @Size(min = 8, max = 32, message = "Password must be between 8 and 32 characters.")
    private String password;

}
