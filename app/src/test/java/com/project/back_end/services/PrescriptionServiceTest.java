package com.project.back_end.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.project.back_end.models.Prescription;
import com.project.back_end.repo.PrescriptionRepository;

class PrescriptionServiceTest {

    private PrescriptionRepository prescriptionRepository;
    private PrescriptionService prescriptionService;

    @BeforeEach
    void setUp() {
        prescriptionRepository = mock(PrescriptionRepository.class);
        prescriptionService = new PrescriptionService(prescriptionRepository);
    }

    @Test
    void savePrescriptionReturnsCreatedWhenSaved() {
        Prescription prescription = prescription();
        when(prescriptionRepository.findByAppointmentId(42L)).thenReturn(List.of());

        ResponseEntity<Map<String, String>> response = prescriptionService.savePrescription(prescription);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals("Prescription saved", response.getBody().get("message"));
        verify(prescriptionRepository).save(prescription);
    }

    @Test
    void savePrescriptionRejectsDuplicateAppointment() {
        Prescription prescription = prescription();
        when(prescriptionRepository.findByAppointmentId(42L)).thenReturn(List.of(prescription));

        ResponseEntity<Map<String, String>> response = prescriptionService.savePrescription(prescription);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verify(prescriptionRepository, org.mockito.Mockito.never()).save(prescription);
    }

    @Test
    void savePrescriptionReturnsServerErrorWhenRepositoryFails() {
        Prescription prescription = prescription();
        when(prescriptionRepository.findByAppointmentId(42L)).thenReturn(List.of());
        when(prescriptionRepository.save(prescription))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"));

        ResponseEntity<Map<String, String>> response = prescriptionService.savePrescription(prescription);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
    }

    @Test
    void getPrescriptionReturnsFoundPrescriptions() {
        Prescription prescription = prescription();
        when(prescriptionRepository.findByAppointmentId(42L)).thenReturn(List.of(prescription));

        ResponseEntity<Map<String, Object>> response = prescriptionService.getPrescription(42L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(List.of(prescription), response.getBody().get("prescriptions"));
    }

    @Test
    void getPrescriptionReturnsNotFoundWhenNoneExist() {
        when(prescriptionRepository.findByAppointmentId(42L)).thenReturn(List.of());

        ResponseEntity<Map<String, Object>> response = prescriptionService.getPrescription(42L);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test
    void getPrescriptionReturnsServerErrorWhenRepositoryFails() {
        when(prescriptionRepository.findByAppointmentId(42L))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"));

        ResponseEntity<Map<String, Object>> response = prescriptionService.getPrescription(42L);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
    }

    private Prescription prescription() {
        return new Prescription("Patient Example", 42L, "Medication", "Once daily", null);
    }
}
