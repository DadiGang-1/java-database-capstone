package com.project.back_end.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.project.back_end.models.Prescription;
import com.project.back_end.services.PrescriptionService;
import com.project.back_end.services.Service;

class PrescriptionControllerTest {

    private PrescriptionService prescriptionService;
    private Service service;
    private PrescriptionController controller;

    @BeforeEach
    void setUp() {
        prescriptionService = mock(PrescriptionService.class);
        service = mock(Service.class);
        controller = new PrescriptionController(prescriptionService, service);
    }

    @Test
    void savePrescriptionValidatesDoctorTokenAndReturnsServiceResponse() {
        String token = "doctor-token";
        Prescription prescription = new Prescription();
        ResponseEntity<Map<String, String>> saved =
                ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "Prescription saved"));
        when(service.validateToken(token, "doctor"))
                .thenReturn(ResponseEntity.ok(Map.of("message", "Token is valid")));
        when(prescriptionService.savePrescription(prescription)).thenReturn(saved);

        assertEquals(saved, controller.savePrescription(token, prescription));
        verify(prescriptionService).savePrescription(prescription);
    }

    @Test
    void savePrescriptionDoesNotCallServiceWhenDoctorTokenIsInvalid() {
        String token = "invalid-token";
        Prescription prescription = new Prescription();
        ResponseEntity<Map<String, String>> unauthorized = ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Invalid or expired token"));
        when(service.validateToken(token, "doctor")).thenReturn(unauthorized);

        assertEquals(unauthorized, controller.savePrescription(token, prescription));
        verify(prescriptionService, never()).savePrescription(prescription);
    }

    @Test
    void getPrescriptionReturnsPrescriptionServiceResponse() {
        String token = "doctor-token";
        ResponseEntity<Map<String, Object>> prescription =
                ResponseEntity.ok(Map.of("prescriptions", java.util.List.of(new Prescription())));
        when(service.validateToken(token, "doctor"))
                .thenReturn(ResponseEntity.ok(Map.of("message", "Token is valid")));
        when(prescriptionService.getPrescription(42L)).thenReturn(prescription);

        assertEquals(prescription, controller.getPrescription(42L, token));
    }

    @Test
    void getPrescriptionPreservesUnauthorizedStatus() {
        ResponseEntity<Map<String, String>> unauthorized = ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Invalid or expired token"));
        when(service.validateToken("invalid-token", "doctor")).thenReturn(unauthorized);

        ResponseEntity<Map<String, Object>> response = controller.getPrescription(42L, "invalid-token");

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertEquals("Invalid or expired token", response.getBody().get("error"));
    }
}
