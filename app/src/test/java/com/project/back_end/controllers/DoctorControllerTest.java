package com.project.back_end.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.project.back_end.DTO.Login;
import com.project.back_end.models.Doctor;
import com.project.back_end.services.DoctorService;
import com.project.back_end.services.Service;

class DoctorControllerTest {

    private DoctorService doctorService;
    private Service service;
    private DoctorController controller;

    @BeforeEach
    void setUp() {
        doctorService = mock(DoctorService.class);
        service = mock(Service.class);
        controller = new DoctorController(doctorService, service);
    }

    @Test
    void availabilityValidatesRequestedRoleAndReturnsSlots() {
        LocalDate date = LocalDate.of(2026, 12, 2);
        List<String> slots = List.of("09:00-10:00");
        when(service.validateToken("token", "patient"))
                .thenReturn(ResponseEntity.ok(Map.of("message", "Token is valid")));
        when(doctorService.getDoctorAvailability(7L, date)).thenReturn(slots);

        ResponseEntity<Map<String, Object>> response =
                controller.getDoctorAvailability("patient", 7L, date, "token");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(slots, response.getBody().get("availability"));
        verify(service).validateToken("token", "patient");
    }

    @Test
    void availabilityReturnsUnauthorizedWhenTokenIsInvalid() {
        ResponseEntity<Map<String, String>> invalidToken = ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Invalid or expired token"));
        when(service.validateToken("token", "doctor")).thenReturn(invalidToken);

        ResponseEntity<Map<String, Object>> response = controller.getDoctorAvailability(
                "doctor", 7L, LocalDate.of(2026, 12, 2), "token");

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertEquals("Invalid or expired token", response.getBody().get("error"));
    }

    @Test
    void getDoctorsReturnsListUnderDoctorsKey() {
        List<Doctor> doctors = List.of(new Doctor());
        when(doctorService.getDoctors()).thenReturn(doctors);

        ResponseEntity<Map<String, Object>> response = controller.getDoctors();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(doctors, response.getBody().get("doctors"));
    }

    @Test
    void saveDoctorReturnsCreatedForAdminAndConflictForDuplicate() {
        String token = "admin-token";
        Doctor doctor = new Doctor();
        doctor.setEmail("doctor@example.com");
        when(service.validateToken(token, "admin"))
                .thenReturn(ResponseEntity.ok(Map.of("message", "Token is valid")));
        when(doctorService.saveDoctor(doctor)).thenReturn(1, -1);

        ResponseEntity<Map<String, String>> created = controller.saveDoctor(token, doctor);
        ResponseEntity<Map<String, String>> conflict = controller.saveDoctor(token, doctor);

        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        assertEquals("Doctor added to db", created.getBody().get("message"));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
        assertEquals("Doctor already exists", conflict.getBody().get("error"));
    }

    @Test
    void doctorLoginDelegatesToDoctorService() {
        Login login = new Login();
        ResponseEntity<Map<String, String>> loginResponse =
                ResponseEntity.ok(Map.of("message", "Success", "token", "jwt"));
        when(doctorService.validateDoctor(login)).thenReturn(loginResponse);

        assertEquals(loginResponse, controller.doctorLogin(login));
    }

    @Test
    void updateAndDeleteMapServiceResultsToHttpStatuses() {
        String token = "admin-token";
        Doctor doctor = new Doctor();
        doctor.setId(7L);
        when(service.validateToken(token, "admin"))
                .thenReturn(ResponseEntity.ok(Map.of("message", "Token is valid")));
        when(doctorService.updateDoctor(doctor)).thenReturn(-1);
        when(doctorService.deleteDoctor(7L)).thenReturn(-1);

        assertEquals(HttpStatus.NOT_FOUND, controller.updateDoctor(token, doctor).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, controller.deleteDoctor(7L, token).getStatusCode());
    }

    @Test
    void deleteDoctorReturnsInternalErrorWhenRepositoryFails() {
        String token = "admin-token";
        when(service.validateToken(token, "admin"))
                .thenReturn(ResponseEntity.ok(Map.of("message", "Token is valid")));
        when(doctorService.deleteDoctor(7L))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"));

        ResponseEntity<Map<String, String>> response = controller.deleteDoctor(7L, token);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals("Some internal error occurred", response.getBody().get("error"));
    }

    @Test
    void filterPassesNameSpecialtyAndTimeToSharedService() {
        Map<String, Object> result = Map.of("doctors", List.of());
        when(service.filterDoctor("ada", "cardiology", "AM")).thenReturn(result);

        ResponseEntity<Map<String, Object>> response =
                controller.filterDoctors("ada", "AM", "cardiology");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(result, response.getBody());
        verify(service).filterDoctor("ada", "cardiology", "AM");
    }
}
