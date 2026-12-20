package com.agentcoder.dto;

import com.agentcoder.entity.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 100) String password) {
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password) {
    }

    public record VerifyOtpRequest(
            @NotBlank @Email String email,
            @NotBlank @Pattern(regexp = "\\d{6}", message = "OTP must be 6 digits") String otp) {
    }

    public record ResendOtpRequest(
            @NotBlank @Email String email) {
    }

    /** Returned by register / resend-otp. No JWT yet: verify the OTP first. */
    public record OtpSentResponse(String message, String email, boolean otpRequired) {
        public static OtpSentResponse of(String email) {
            return new OtpSentResponse(
                    "A 6-digit verification code has been sent to your email. "
                            + "Enter it to complete signup.",
                    email, true);
        }
    }

    public record AuthResponse(String token, UUID userId, String name, String email, String role) {
        public static AuthResponse of(String token, User user) {
            return new AuthResponse(token, user.getId(), user.getName(),
                    user.getEmail(), user.getRole().name());
        }
    }

    public record UserResponse(UUID userId, String name, String email, String role) {
        public static UserResponse from(User user) {
            return new UserResponse(user.getId(), user.getName(),
                    user.getEmail(), user.getRole().name());
        }
    }
}
