package com.project.back_end.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.project.back_end.models.Appointment;
import com.project.back_end.models.Doctor;
import com.project.back_end.models.Patient;
import com.project.back_end.repo.AppointmentRepository;
import com.project.back_end.repo.DoctorRepository;

class DoctorServiceTest {

    @Test
    void filterDoctorsByTimeMatchesMorningAfternoonAndNoonBoundary() {
        Doctor morningDoctor = doctorWithAvailability("09:00-10:00");
        Doctor noonCrossingDoctor = doctorWithAvailability("11:30-12:30");
        Doctor afternoonDoctor = doctorWithAvailability("14:00-15:00");

        DoctorRepository doctorRepository = mock(DoctorRepository.class);
        when(doctorRepository.findAll())
                .thenReturn(List.of(morningDoctor, noonCrossingDoctor, afternoonDoctor));
        DoctorService service = serviceWith(doctorRepository);

        Map<String, Object> morningResult = service.filterDoctorsByTime("AM");
        Map<String, Object> afternoonResult = service.filterDoctorsByTime("pm");

        assertEquals(List.of(morningDoctor, noonCrossingDoctor), morningResult.get("found"));
        assertEquals(List.of(noonCrossingDoctor, afternoonDoctor), afternoonResult.get("found"));
    }

    @Test
    void filterDoctorsByTimeMatchesExactAvailabilityRange() {
        Doctor matchingDoctor = doctorWithAvailability("09:00-10:00");
        Doctor differentDoctor = doctorWithAvailability("10:00-11:00");

        DoctorRepository doctorRepository = mock(DoctorRepository.class);
        when(doctorRepository.findAll()).thenReturn(List.of(matchingDoctor, differentDoctor));
        DoctorService service = serviceWith(doctorRepository);

        assertEquals(List.of(matchingDoctor), service.filterDoctorsByTime("09:00-10:00").get("found"));
    }

    @Test
    void filterDoctorsByNameSpecialtyAndTimeUsesRepositorySearchAndReturnsEmptyList() {
        DoctorRepository doctorRepository = mock(DoctorRepository.class);
        when(doctorRepository.findByNameContainingIgnoreCaseAndSpecialtyIgnoreCase("lee", "cardiology"))
                .thenReturn(List.of());
        DoctorService service = serviceWith(doctorRepository);

        Map<String, Object> result =
                service.filterDoctorsByNameSpecilityandTime("lee", "cardiology", "AM");

        assertEquals(List.of(), result.get("found"));
        verify(doctorRepository).findByNameContainingIgnoreCaseAndSpecialtyIgnoreCase("lee", "cardiology");
    }

    @Test
    void filterDoctorsByTimeRejectsUnsupportedPeriod() {
        DoctorRepository doctorRepository = mock(DoctorRepository.class);
        when(doctorRepository.findAll()).thenReturn(List.of());
        DoctorService service = serviceWith(doctorRepository);

        assertThrows(IllegalArgumentException.class, () -> service.filterDoctorsByTime("evening"));
    }

    @Test
    void getDoctorAvailabilityHandlesTimeRangeSlotsAndRemovesBookedStartTimes() {
        LocalDate date = LocalDate.of(2026, 12, 1);
        Doctor doctor = doctorWithAvailability("09:00-10:00", "10:00-11:00");
        doctor.setId(5L);

        DoctorRepository doctorRepository = mock(DoctorRepository.class);
        when(doctorRepository.findById(5L)).thenReturn(Optional.of(doctor));
        AppointmentRepository appointmentRepository = mock(AppointmentRepository.class);
        when(appointmentRepository.findByDoctorIdAndAppointmentTimeBetween(
                5L, date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(
                        new Appointment(
                                doctor,
                                new Patient(),
                                LocalDateTime.of(2026, 12, 1, 9, 0),
                                0)));
        DoctorService service = new DoctorService(
                doctorRepository,
                appointmentRepository,
                mock(TokenService.class));

        assertEquals(List.of("10:00-11:00"), service.getDoctorAvailability(5L, date));
    }

    @Test
    void deleteDoctorRemovesAppointmentsBeforeDeletingDoctor() {
        Doctor doctor = new Doctor();
        DoctorRepository doctorRepository = mock(DoctorRepository.class);
        AppointmentRepository appointmentRepository = mock(AppointmentRepository.class);
        when(doctorRepository.findById(5L)).thenReturn(Optional.of(doctor));
        DoctorService service = new DoctorService(
                doctorRepository,
                appointmentRepository,
                mock(TokenService.class));

        assertEquals(1, service.deleteDoctor(5L));

        InOrder deletionOrder = inOrder(appointmentRepository, doctorRepository);
        deletionOrder.verify(doctorRepository).findById(5L);
        deletionOrder.verify(appointmentRepository).deleteAllByDoctorId(5L);
        deletionOrder.verify(doctorRepository).delete(doctor);
    }

    private DoctorService serviceWith(DoctorRepository doctorRepository) {
        return new DoctorService(
                doctorRepository,
                mock(AppointmentRepository.class),
                mock(TokenService.class));
    }

    private Doctor doctorWithAvailability(String... slots) {
        Doctor doctor = new Doctor();
        doctor.setAvailableTimes(List.of(slots));
        return doctor;
    }
}
