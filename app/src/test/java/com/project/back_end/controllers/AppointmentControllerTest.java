package com.project.back_end.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.project.back_end.models.Appointment;
import com.project.back_end.models.Doctor;
import com.project.back_end.models.Patient;
import com.project.back_end.services.AppointmentService;
import com.project.back_end.services.Service;

class AppointmentControllerTest {

    private AppointmentService appointmentService;
    private Service service;
    private AppointmentController controller;

    @BeforeEach
    void setUp() {
        appointmentService = mock(AppointmentService.class);
        service = mock(Service.class);
        controller = new AppointmentController(appointmentService, service);
    }

    @Test
    void bookAppointmentReturnsCreatedWhenTokenAndScheduleAreValid() {
        String token = "patient-token";
        Appointment appointment = mock(Appointment.class);
        Doctor doctor = mock(Doctor.class);
        Patient patient = mock(Patient.class);
        when(appointment.getDoctor()).thenReturn(doctor);
        when(doctor.getId()).thenReturn(2L);
        when(appointment.getPatient()).thenReturn(patient);
        when(patient.getId()).thenReturn(1L);
        when(appointment.getAppointmentTime()).thenReturn(LocalDateTime.now().plusDays(1));
        when(service.validateToken(token, "patient"))
                .thenReturn(ResponseEntity.ok(Map.of("message", "Token is valid")));
        when(service.validateAppointment(appointment)).thenReturn(1);
        when(appointmentService.bookAppointment(appointment)).thenReturn(1);

        ResponseEntity<Map<String, String>> response = controller.bookAppointment(token, appointment);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals("Appointment booked successfully", response.getBody().get("message"));
        verify(appointmentService).bookAppointment(appointment);
    }

    @Test
    void bookAppointmentRejectsInvalidTokenWithoutSaving() {
        String token = "invalid-token";
        Appointment appointment = mock(Appointment.class);
        ResponseEntity<Map<String, String>> unauthorized = ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Invalid or expired token"));
        when(service.validateToken(token, "patient")).thenReturn(unauthorized);

        ResponseEntity<Map<String, String>> response = controller.bookAppointment(token, appointment);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verify(appointmentService, never()).bookAppointment(appointment);
    }

    @Test
    void bookAppointmentReturnsConflictWhenTimeSlotIsUnavailable() {
        String token = "patient-token";
        Appointment appointment = mock(Appointment.class);
        Doctor doctor = mock(Doctor.class);
        Patient patient = mock(Patient.class);
        when(appointment.getDoctor()).thenReturn(doctor);
        when(doctor.getId()).thenReturn(2L);
        when(appointment.getPatient()).thenReturn(patient);
        when(patient.getId()).thenReturn(1L);
        when(appointment.getAppointmentTime()).thenReturn(LocalDateTime.now().plusDays(1));
        when(service.validateToken(token, "patient"))
                .thenReturn(ResponseEntity.ok(Map.of("message", "Token is valid")));
        when(service.validateAppointment(appointment)).thenReturn(0);

        ResponseEntity<Map<String, String>> response = controller.bookAppointment(token, appointment);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        verify(appointmentService, never()).bookAppointment(appointment);
    }

    @Test
    void getAppointmentsReturnsTokenValidationFailureStatus() {
        ResponseEntity<Map<String, String>> unauthorized = ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Invalid or expired token"));
        when(service.validateToken("bad-token", "doctor")).thenReturn(unauthorized);

        ResponseEntity<Map<String, Object>> response = controller.getAppointments(
                java.time.LocalDate.now(), "patient", "bad-token");

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertEquals("Invalid or expired token", response.getBody().get("error"));
    }

    @Test
    void getAppointmentsDoesNotReturnServiceErrorsAsSuccessfulResponses() {
        LocalDate date = LocalDate.now();
        when(service.validateToken("doctor-token", "doctor"))
                .thenReturn(ResponseEntity.ok(Map.of("message", "Token is valid")));
        when(appointmentService.getAppointment("null", date, "doctor-token"))
                .thenReturn(Map.of("error", "Could not retrieve appointments"));

        ResponseEntity<Map<String, Object>> response =
                controller.getAppointments(date, "null", "doctor-token");

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals("Could not retrieve appointments", response.getBody().get("error"));
    }

    @Test
    void updateAndCancelDelegateAfterValidatingPatientToken() {
        String token = "patient-token";
        Appointment appointment = mock(Appointment.class);
        ResponseEntity<Map<String, String>> tokenValid = ResponseEntity.ok(Map.of("message", "Token is valid"));
        ResponseEntity<Map<String, String>> updateResponse = ResponseEntity.ok(Map.of("message", "updated"));
        ResponseEntity<Map<String, String>> cancelResponse = ResponseEntity.ok(Map.of("message", "canceled"));
        when(service.validateToken(token, "patient")).thenReturn(tokenValid);
        when(appointmentService.updateAppointment(appointment)).thenReturn(updateResponse);
        when(appointmentService.cancelAppointment(12L, token)).thenReturn(cancelResponse);

        assertEquals(updateResponse, controller.updateAppointment(token, appointment));
        assertEquals(cancelResponse, controller.cancelAppointment(12L, token));
        verify(appointmentService).updateAppointment(appointment);
        verify(appointmentService).cancelAppointment(12L, token);
    }
}
