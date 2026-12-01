package com.project.back_end.controllers;

import java.util.Locale;
import java.util.Map;

import jakarta.validation.Valid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.back_end.DTO.Login;
import com.project.back_end.models.Patient;
import com.project.back_end.services.PatientService;
import com.project.back_end.services.Service;

@RestController
@RequestMapping("/patient")
public class PatientController {

    private static final Logger logger = LoggerFactory.getLogger(PatientController.class);

    private final PatientService patientService;
    private final Service service;

    public PatientController(PatientService patientService, Service service) {
        this.patientService = patientService;
        this.service = service;
    }

    @GetMapping("/{token}")
    public ResponseEntity<Map<String, Object>> getPatientDetails(
            @PathVariable("token") String token) {
        ResponseEntity<Map<String, String>> tokenValidation = service.validateToken(token, "patient");
        if (!tokenValidation.getStatusCode().is2xxSuccessful()) {
            return tokenValidationError(tokenValidation);
        }

        return patientService.getPatientDetails(token);
    }

    @PostMapping
    public ResponseEntity<Map<String, String>> createPatient(@Valid @RequestBody Patient patient) {
        if (patient == null
                || patient.getEmail() == null || patient.getEmail().isBlank()
                || patient.getPhone() == null || patient.getPhone().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Email and phone are required"));
        }

        try {
            if (!service.validatePatient(patient)) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("error", "Patient with email id or phone no already exist"));
            }
        } catch (DataAccessException exception) {
            logger.error("Could not check whether patient already exists", exception);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Internal server error"));
        }

        if (patientService.createPatient(patient) != 1) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Internal server error"));
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "Signup successful"));
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> patientLogin(@RequestBody Login login) {
        return service.validatePatientLogin(login);
    }

    @GetMapping({ "/{id}/{token}", "/{id}/patient/{token}" })
    public ResponseEntity<Map<String, Object>> getPatientAppointments(
            @PathVariable("id") Long id,
            @PathVariable("token") String token) {
        ResponseEntity<Map<String, String>> tokenValidation = service.validateToken(token, "patient");
        if (!tokenValidation.getStatusCode().is2xxSuccessful()) {
            return tokenValidationError(tokenValidation);
        }

        return patientService.getPatientAppointment(id, token);
    }

    @GetMapping("/{id}/doctor/{token}")
    public ResponseEntity<Map<String, Object>> getPatientAppointmentsForDoctor(
            @PathVariable("id") Long id,
            @PathVariable("token") String token) {
        ResponseEntity<Map<String, String>> tokenValidation = service.validateToken(token, "doctor");
        if (!tokenValidation.getStatusCode().is2xxSuccessful()) {
            return tokenValidationError(tokenValidation);
        }

        return patientService.getPatientAppointmentsForDoctor(id, token);
    }

    @GetMapping("/filter/{condition}/{name}/{token}")
    public ResponseEntity<Map<String, Object>> filterPatientAppointments(
            @PathVariable("condition") String condition,
            @PathVariable("name") String name,
            @PathVariable("token") String token) {
        ResponseEntity<Map<String, String>> tokenValidation = service.validateToken(token, "patient");
        if (!tokenValidation.getStatusCode().is2xxSuccessful()) {
            return tokenValidationError(tokenValidation);
        }

        return service.filterPatient(normalizeCondition(condition), name, token);
    }

    private String normalizeCondition(String condition) {
        if (condition == null) {
            return null;
        }

        return switch (condition.trim().toLowerCase(Locale.ROOT)) {
            case "upcoming" -> "future";
            default -> condition;
        };
    }

    private ResponseEntity<Map<String, Object>> tokenValidationError(
            ResponseEntity<Map<String, String>> tokenValidation) {
        Map<String, String> body = tokenValidation.getBody();
        String message = body == null
                ? "Token validation failed"
                : body.getOrDefault("error", "Token validation failed");
        return ResponseEntity.status(tokenValidation.getStatusCode())
                .body(Map.of("error", message));
    }
}
