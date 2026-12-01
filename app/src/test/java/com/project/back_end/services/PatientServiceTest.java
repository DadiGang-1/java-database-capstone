package com.project.back_end.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.project.back_end.DTO.AppointmentDTO;
import com.project.back_end.models.Appointment;
import com.project.back_end.models.Doctor;
import com.project.back_end.models.Patient;
import com.project.back_end.repo.AppointmentRepository;
import com.project.back_end.repo.PatientRepository;

class PatientServiceTest {

    private PatientRepository patientRepository;
    private AppointmentRepository appointmentRepository;
    private TokenService tokenService;
    private PatientService patientService;

    @BeforeEach
    void setUp() {
        patientRepository = mock(PatientRepository.class);
        appointmentRepository = mock(AppointmentRepository.class);
        tokenService = mock(TokenService.class);
        patientService = new PatientService(patientRepository, appointmentRepository, tokenService);
    }

    @Test
    void createPatientReturnsOneOnSuccessAndZeroOnPersistenceFailure() {
        Patient patient = new Patient();
        when(patientRepository.saveAndFlush(patient)).thenReturn(patient);
        assertEquals(1, patientService.createPatient(patient));

        when(patientRepository.saveAndFlush(patient))
                .thenThrow(new DataIntegrityViolationException("duplicate patient"));
        assertEquals(0, patientService.createPatient(patient));
    }

    @Test
    void getPatientAppointmentRejectsPatientIdThatDoesNotMatchToken() {
        Patient tokenPatient = new Patient();
        tokenPatient.setId(10L);
        when(tokenService.validateToken("valid-token", "patient")).thenReturn(true);
        when(tokenService.extractIdentifier("valid-token")).thenReturn("patient@example.com");
        when(patientRepository.findByEmail("patient@example.com")).thenReturn(tokenPatient);

        ResponseEntity<Map<String, Object>> response =
                patientService.getPatientAppointment(11L, "valid-token");

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verify(appointmentRepository, org.mockito.Mockito.never()).findByPatientId(11L);
    }

    @Test
    void getPatientAppointmentReturnsAppointmentDtosForMatchingPatient() {
        Patient patient = new Patient();
        patient.setId(10L);
        patient.setName("Pat Example");
        patient.setEmail("patient@example.com");
        patient.setPhone("1234567890");
        patient.setAddress("1 Example Street");

        Doctor doctor = new Doctor();
        doctor.setId(20L);
        doctor.setName("Dr Example");

        Appointment appointment = new Appointment(
                doctor, patient, LocalDateTime.of(2026, 12, 1, 10, 0), 0);
        appointment.setId(30L);

        when(tokenService.validateToken("valid-token", "patient")).thenReturn(true);
        when(tokenService.extractIdentifier("valid-token")).thenReturn("patient@example.com");
        when(patientRepository.findByEmail("patient@example.com")).thenReturn(patient);
        when(appointmentRepository.findByPatientId(10L)).thenReturn(List.of(appointment));

        ResponseEntity<Map<String, Object>> response =
                patientService.getPatientAppointment(10L, "valid-token");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        List<?> appointments = (List<?>) response.getBody().get("appointments");
        assertEquals(1, appointments.size());
        AppointmentDTO dto = (AppointmentDTO) appointments.get(0);
        assertEquals(30L, dto.getId());
        assertEquals("Dr Example", dto.getDoctorName());
        assertEquals("Pat Example", dto.getPatientName());
    }

    @Test
    void getPatientAppointmentsForDoctorOnlyReturnsAppointmentsAssignedToTokenDoctor() {
        Doctor doctor = new Doctor();
        doctor.setId(20L);
        doctor.setName("Dr Example");
        doctor.setEmail("doctor@example.com");
        Patient patient = new Patient();
        patient.setId(10L);
        patient.setName("Pat Example");
        patient.setEmail("patient@example.com");
        patient.setPhone("1234567890");
        patient.setAddress("1 Example Street");
        Appointment appointment = new Appointment(
                doctor, patient, LocalDateTime.of(2026, 12, 1, 10, 0), 0);

        when(tokenService.validateToken("doctor-token", "doctor")).thenReturn(true);
        when(tokenService.extractIdentifier("doctor-token")).thenReturn("doctor@example.com");
        when(appointmentRepository.findByPatientIdAndDoctorEmail(10L, "doctor@example.com"))
                .thenReturn(List.of(appointment));

        ResponseEntity<Map<String, Object>> response =
                patientService.getPatientAppointmentsForDoctor(10L, "doctor-token");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(1, ((List<?>) response.getBody().get("appointments")).size());
        verify(appointmentRepository).findByPatientIdAndDoctorEmail(10L, "doctor@example.com");
    }

    @Test
    void filterByConditionMapsPastToStatusOne() {
        when(appointmentRepository.findByPatient_IdAndStatusOrderByAppointmentTimeAsc(10L, 1))
                .thenReturn(List.of());

        ResponseEntity<Map<String, Object>> response = patientService.filterByCondition(" PAST ", 10L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(appointmentRepository).findByPatient_IdAndStatusOrderByAppointmentTimeAsc(10L, 1);
    }
}
