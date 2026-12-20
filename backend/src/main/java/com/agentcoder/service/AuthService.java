package com.agentcoder.service;

import com.agentcoder.config.JwtService;
import com.agentcoder.dto.AuthDtos.AuthResponse;
import com.agentcoder.dto.AuthDtos.LoginRequest;
import com.agentcoder.dto.AuthDtos.OtpSentResponse;
import com.agentcoder.dto.AuthDtos.RegisterRequest;
import com.agentcoder.dto.AuthDtos.ResendOtpRequest;
import com.agentcoder.dto.AuthDtos.VerifyOtpRequest;
import com.agentcoder.entity.User;
import com.agentcoder.exception.ApiException;
import com.agentcoder.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
public class AuthService {

    static final Duration OTP_VALIDITY = Duration.ofMinutes(10);
    static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    static final int MAX_OTP_ATTEMPTS = 5;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailService emailService;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService, EmailService emailService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.emailService = emailService;
    }

    /**
     * Signup step 1: save the user as unverified and email a 6-digit OTP.
     * No JWT is returned until the OTP is verified.
     * Re-registering an unverified email updates name/password and sends a
     * fresh OTP, so a lost OTP never blocks signup.
     */
    @Transactional
    public OtpSentResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        Optional<User> existing = userRepository.findByEmailIgnoreCase(email);
        User user;
        if (existing.isPresent()) {
            user = existing.get();
            if (user.isEmailVerified()) {
                throw ApiException.conflict("An account with this email already exists. Please log in.");
            }
            user.setName(request.name().trim());
            user.setPasswordHash(passwordEncoder.encode(request.password()));
        } else {
            user = new User(request.name().trim(), email,
                    passwordEncoder.encode(request.password()));
        }
        String otp = issueOtp(user);
        userRepository.save(user);
        emailService.sendOtp(user.getEmail(), otp);
        return OtpSentResponse.of(user.getEmail());
    }

    /**
     * Signup step 2: check the OTP, mark the email verified, return a JWT
     * (same shape as login).
     * noRollbackFor: a wrong OTP must still save the attempt count.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse verifyOtp(VerifyOtpRequest request) {
        String email = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> ApiException.badRequest(
                        "No account found for this email. Please sign up first."));
        if (user.isEmailVerified()) {
            throw ApiException.badRequest("This email is already verified. Please log in.");
        }
        if (user.getOtpHash() == null || user.getOtpExpiry() == null
                || Instant.now().isAfter(user.getOtpExpiry())) {
            throw ApiException.badRequest(
                    "The verification code has expired. Please request a new code.");
        }
        if (!passwordEncoder.matches(request.otp().trim(), user.getOtpHash())) {
            int attempts = user.getOtpAttempts() + 1;
            user.setOtpAttempts(attempts);
            if (attempts >= MAX_OTP_ATTEMPTS) {
                clearOtp(user);
                userRepository.save(user);
                throw ApiException.badRequest(
                        "Too many wrong attempts. Please request a new verification code.");
            }
            userRepository.save(user);
            throw ApiException.badRequest("Incorrect verification code. Please check and try again.");
        }
        user.setEmailVerified(true);
        clearOtp(user);
        userRepository.save(user);
        return AuthResponse.of(jwtService.generateToken(user), user);
    }

    /** Send a fresh OTP to an unverified account (60-second cooldown). */
    @Transactional
    public OtpSentResponse resendOtp(ResendOtpRequest request) {
        String email = request.email().trim().toLowerCase();
        Optional<User> existing = userRepository.findByEmailIgnoreCase(email);
        if (existing.isEmpty() || existing.get().isEmailVerified()) {
            // Generic response: do not reveal whether the email is registered.
            return OtpSentResponse.of(email);
        }
        User user = existing.get();
        if (user.getOtpLastSentAt() != null
                && Instant.now().isBefore(user.getOtpLastSentAt().plus(RESEND_COOLDOWN))) {
            throw ApiException.tooManyRequests(
                    "Please wait 60 seconds before requesting a new code.");
        }
        String otp = issueOtp(user);
        userRepository.save(user);
        emailService.sendOtp(user.getEmail(), otp);
        return OtpSentResponse.of(user.getEmail());
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid email or password");
        }
        if (!user.isEmailVerified()) {
            throw ApiException.forbidden(
                    "Your email is not verified yet. Enter the verification code sent to your email.",
                    "EMAIL_NOT_VERIFIED");
        }
        return AuthResponse.of(jwtService.generateToken(user), user);
    }

    /** Stores only the OTP hash; returns the plain OTP for the email. */
    private String issueOtp(User user) {
        String otp = String.format("%06d", secureRandom.nextInt(1_000_000));
        user.setOtpHash(passwordEncoder.encode(otp));
        user.setOtpExpiry(Instant.now().plus(OTP_VALIDITY));
        user.setOtpAttempts(0);
        user.setOtpLastSentAt(Instant.now());
        return otp;
    }

    private void clearOtp(User user) {
        user.setOtpHash(null);
        user.setOtpExpiry(null);
        user.setOtpAttempts(0);
    }
}
