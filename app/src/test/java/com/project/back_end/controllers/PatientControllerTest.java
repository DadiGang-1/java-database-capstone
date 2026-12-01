package com.project.back_end.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.project.back_end.DTO.Login;
import com.project.back_end.models.Patient;
import com.project.back_end.services.PatientService;
import com.project.back_end.services.Service;

class PatientControllerTest {

    private PatientService patientService;
    private Service service;
    private PatientController controller;

    @BeforeEach
    void setUp() {
        patientService = mock(PatientService.class);
        service = mock(Service.class);
        controller = new PatientController(patientService, service);
    }

    @Test
    void getPatientDetailsValidatesTokenAndReturnsDetails() {
        String token = "patient-token";
        ResponseEntity<Map<String, Object>> details =
                ResponseEntity.ok(Map.of("patient", new Patient()));
        when(service.validateToken(token, "patient"))
                .thenReturn(ResponseEntity.ok(Map.of("message", "Token is valid")));
        when(patientService.getPatientDetails(token)).thenReturn(details);

        assertEquals(details, controller.getPatientDetails(token));
        verify(patientService).getPatientDetails(token);
    }

    @Test
    void getPatientAppointmentsReturnsUnauthorizedForInvalidToken() {
        ResponseEntity<Map<String, String>> invalidToken = ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Invalid or expired token"));
        when(service.validateToken("bad-token", "patient")).thenReturn(invalidToken);

        ResponseEntity<Map<String, Object>> response =
                controller.getPatientAppointments(3L, "bad-token");

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertEquals("Invalid or expired token", response.getBody().get("error"));
    }

    @Test
    void createPatientReturnsCreatedOrConflictBasedOnDuplicateValidation() {
        Patient patient = new Patient();
        patient.setEmail("patient@example.com");
        patient.setPhone("1234567890");
        when(patientService.createPatient(patient)).thenReturn(1);
        when(service.validatePatient(patient)).thenReturn(true, false);

        ResponseEntity<Map<String, String>> created = controller.createPatient(patient);
        ResponseEntity<Map<String, String>> conflict = controller.createPatient(patient);

        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        assertEquals("Signup successful", created.getBody().get("message"));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
        assertEquals("Patient with email id or phone no already exist", conflict.getBody().get("error"));
    }

    @Test
    void patientLoginDelegatesToSharedService() {
        Login login = new Login();
        ResponseEntity<Map<String, String>> loginResponse =
                ResponseEntity.ok(Map.of("message", "Success", "token", "jwt"));
        when(service.validatePatientLogin(login)).thenReturn(loginResponse);

        assertEquals(loginResponse, controller.patientLogin(login));
    }

    @Test
    void filterMapsUpcomingConditionToFuture() {
        String token = "patient-token";
        ResponseEntity<Map<String, Object>> filtered =
                ResponseEntity.ok(Map.of("appointments", java.util.List.of()));
        when(service.validateToken(token, "patient"))
                .thenReturn(ResponseEntity.ok(Map.of("message", "Token is valid")));
        when(service.filterPatient("future", "Dr Smith", token)).thenReturn(filtered);

        assertEquals(filtered, controller.filterPatientAppointments("upcoming", "Dr Smith", token));
        verify(service).filterPatient("future", "Dr Smith", token);
    }
}
