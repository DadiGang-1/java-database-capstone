package com.project.back_end.services;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.project.back_end.models.Doctor;
import com.project.back_end.repo.AppointmentRepository;
import com.project.back_end.repo.DoctorRepository;
import com.project.back_end.repo.PatientRepository;

class AppointmentServiceTest {

    @Test
    void getAppointmentTreatsNullPathValueAsNoPatientFilter() {
        LocalDate date = LocalDate.of(2026, 12, 1);
        Doctor doctor = new Doctor();
        doctor.setId(7L);

        AppointmentRepository appointmentRepository = mock(AppointmentRepository.class);
        DoctorRepository doctorRepository = mock(DoctorRepository.class);
        TokenService tokenService = mock(TokenService.class);
        when(tokenService.validateToken("doctor-token", "doctor")).thenReturn(true);
        when(tokenService.extractIdentifier("doctor-token")).thenReturn("doctor@example.com");
        when(doctorRepository.findByEmail("doctor@example.com")).thenReturn(doctor);
        when(appointmentRepository.findByDoctorIdAndAppointmentTimeBetween(
                7L, date.atStartOfDay(), date.plusDays(1).atStartOfDay().minusNanos(1)))
                .thenReturn(List.of());

        AppointmentService service = new AppointmentService(
                appointmentRepository,
                mock(PatientRepository.class),
                doctorRepository,
                tokenService,
                mock(Service.class));

        Map<String, Object> result = service.getAppointment("null", date, "doctor-token");

        assertTrue(((List<?>) result.get("appointments")).isEmpty());
        verify(appointmentRepository).findByDoctorIdAndAppointmentTimeBetween(
                7L, date.atStartOfDay(), date.plusDays(1).atStartOfDay().minusNanos(1));
        verify(appointmentRepository, never())
                .findByDoctorIdAndPatient_NameContainingIgnoreCaseAndAppointmentTimeBetween(
                        7L, "null", date.atStartOfDay(), date.plusDays(1).atStartOfDay().minusNanos(1));
    }
}
