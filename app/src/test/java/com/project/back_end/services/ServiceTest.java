package com.project.back_end.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.project.back_end.DTO.Login;
import com.project.back_end.models.Admin;
import com.project.back_end.models.Appointment;
import com.project.back_end.models.Doctor;
import com.project.back_end.models.Patient;
import com.project.back_end.repo.AdminRepository;
import com.project.back_end.repo.DoctorRepository;
import com.project.back_end.repo.PatientRepository;

class ServiceTest {

    private TokenService tokenService;
    private AdminRepository adminRepository;
    private DoctorRepository doctorRepository;
    private PatientRepository patientRepository;
    private DoctorService doctorService;
    private PatientService patientService;
    private Service service;

    @BeforeEach
    void setUp() {
        tokenService = mock(TokenService.class);
        adminRepository = mock(AdminRepository.class);
        doctorRepository = mock(DoctorRepository.class);
        patientRepository = mock(PatientRepository.class);
        doctorService = mock(DoctorService.class);
        patientService = mock(PatientService.class);
        service = new Service(
                tokenService,
                adminRepository,
                doctorRepository,
                patientRepository,
                doctorService,
                patientService);
    }

    @Test
    void validateTokenReturnsUnauthorizedForInvalidToken() {
        when(tokenService.validateToken("bad-token", "patient")).thenReturn(false);

        ResponseEntity<Map<String, String>> response = service.validateToken("bad-token", "PATIENT");

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertEquals("Invalid or expired token", response.getBody().get("error"));
    }

    @Test
    void validateAdminReturnsTokenForValidCredentials() {
        Admin credentials = new Admin("admin", "secret");
        when(adminRepository.findByUsername("admin")).thenReturn(new Admin("admin", "secret"));
        when(tokenService.generateToken("admin")).thenReturn("signed-token");

        ResponseEntity<Map<String, String>> response = service.validateAdmin(credentials);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("signed-token", response.getBody().get("token"));
    }

    @Test
    void filterDoctorDelegatesCombinedFiltersAndReturnsDoctorsKey() {
        Doctor doctor = new Doctor();
        when(doctorService.filterDoctorsByNameSpecilityandTime("Lee", "Cardiology", "AM"))
                .thenReturn(Map.of("found", List.of(doctor)));

        Map<String, Object> response = service.filterDoctor(" Lee ", "Cardiology", "AM");

        assertEquals(List.of(doctor), response.get("doctors"));
        verify(doctorService).filterDoctorsByNameSpecilityandTime("Lee", "Cardiology", "AM");
    }

    @Test
    void validateAppointmentReturnsOneWhenRequestedSlotIsAvailable() {
        Doctor doctor = new Doctor();
        doctor.setId(5L);
        when(doctorRepository.findById(5L)).thenReturn(Optional.of(doctor));
        when(doctorService.getDoctorAvailability(5L, LocalDate.of(2026, 12, 1)))
                .thenReturn(List.of("09:00"));

        Appointment appointment = new Appointment();
        appointment.setDoctor(doctor);
        appointment.setAppointmentTime(LocalDateTime.of(2026, 12, 1, 9, 0));

        assertEquals(1, service.validateAppointment(appointment));

        appointment.setAppointmentTime(LocalDateTime.of(2026, 12, 1, 10, 0));
        assertEquals(0, service.validateAppointment(appointment));
    }

    @Test
    void validateAppointmentReturnsMinusOneWhenDoctorDoesNotExist() {
        when(doctorRepository.findById(5L)).thenReturn(Optional.empty());
        Doctor doctor = new Doctor();
        doctor.setId(5L);
        Appointment appointment = new Appointment();
        appointment.setDoctor(doctor);
        appointment.setAppointmentTime(LocalDateTime.of(2026, 12, 1, 9, 0));

        assertEquals(-1, service.validateAppointment(appointment));
    }

    @Test
    void validatePatientReturnsFalseWhenEmailOrPhoneAlreadyExists() {
        Patient candidate = new Patient();
        candidate.setEmail("patient@example.com");
        candidate.setPhone("1234567890");
        when(patientRepository.findByEmailOrPhone("patient@example.com", "1234567890"))
                .thenReturn(null, new Patient());

        assertTrue(service.validatePatient(candidate));
        assertFalse(service.validatePatient(candidate));
    }

    @Test
    void validatePatientLoginReturnsTokenForValidCredentials() {
        Login login = new Login();
        login.setIdentifier("patient@example.com");
        login.setPassword("secret");
        Patient patient = new Patient();
        patient.setEmail("patient@example.com");
        patient.setPassword("secret");
        when(patientRepository.findByEmail("patient@example.com")).thenReturn(patient);
        when(tokenService.generateToken("patient@example.com")).thenReturn("patient-token");

        ResponseEntity<Map<String, String>> response = service.validatePatientLogin(login);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("patient-token", response.getBody().get("token"));
    }

    @Test
    void filterPatientDelegatesToCombinedPatientFilter() {
        Patient patient = new Patient();
        patient.setId(12L);
        when(tokenService.validateToken("patient-token", "patient")).thenReturn(true);
        when(tokenService.extractIdentifier("patient-token")).thenReturn("patient@example.com");
        when(patientRepository.findByEmail("patient@example.com")).thenReturn(patient);
        ResponseEntity<Map<String, Object>> expected =
                ResponseEntity.ok(Map.of("appointments", List.of()));
        when(patientService.filterByDoctorAndCondition("past", "Dr Lee", 12L)).thenReturn(expected);

        ResponseEntity<Map<String, Object>> response =
                service.filterPatient("past", " Dr Lee ", "patient-token");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(patientService).filterByDoctorAndCondition("past", "Dr Lee", 12L);
    }
}
