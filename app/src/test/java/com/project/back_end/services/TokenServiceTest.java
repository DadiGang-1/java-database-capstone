package com.project.back_end.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.project.back_end.models.Admin;
import com.project.back_end.models.Doctor;
import com.project.back_end.models.Patient;
import com.project.back_end.repo.AdminRepository;
import com.project.back_end.repo.DoctorRepository;
import com.project.back_end.repo.PatientRepository;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

class TokenServiceTest {

    private static final String SECRET = "a-test-signing-secret-that-is-at-least-32-bytes";

    private AdminRepository adminRepository;
    private DoctorRepository doctorRepository;
    private PatientRepository patientRepository;
    private TokenService tokenService;

    @BeforeEach
    void setUp() {
        adminRepository = mock(AdminRepository.class);
        doctorRepository = mock(DoctorRepository.class);
        patientRepository = mock(PatientRepository.class);
        tokenService = new TokenService(
                adminRepository,
                doctorRepository,
                patientRepository,
                SECRET);
    }

    @Test
    void generatedTokenContainsIdentifierAndExpiresAfterSevenDays() {
        String token = tokenService.generateToken("admin-user");
        SecretKey signingKey = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Claims claims = Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token).getPayload();

        assertEquals("admin-user", tokenService.extractIdentifier(token));
        assertEquals(
                Duration.ofDays(7).toMillis(),
                claims.getExpiration().getTime() - claims.getIssuedAt().getTime());
    }

    @Test
    void validateTokenChecksTheRepositoryForEachUserType() {
        String adminToken = tokenService.generateToken("admin-user");
        String doctorToken = tokenService.generateToken("doctor@example.com");
        String patientToken = tokenService.generateToken("patient@example.com");
        when(adminRepository.findByUsername("admin-user")).thenReturn(new Admin("admin-user", "secret"));
        when(doctorRepository.findByEmail("doctor@example.com")).thenReturn(new Doctor());
        when(patientRepository.findByEmail("patient@example.com")).thenReturn(new Patient());

        assertTrue(tokenService.validateToken(adminToken, "ADMIN"));
        assertTrue(tokenService.validateToken(doctorToken, "doctor"));
        assertTrue(tokenService.validateToken(patientToken, "patient"));
    }

    @Test
    void validateTokenReturnsFalseForInvalidTokenOrUnknownUser() {
        String token = tokenService.generateToken("unknown@example.com");

        assertFalse(tokenService.validateToken("not-a-jwt", "patient"));
        assertFalse(tokenService.validateToken(token, "patient"));
        assertFalse(tokenService.validateToken(token, "unknown-role"));
    }

    @Test
    void generateTokenRejectsBlankIdentifier() {
        assertThrows(IllegalArgumentException.class, () -> tokenService.generateToken(" "));
    }
}
