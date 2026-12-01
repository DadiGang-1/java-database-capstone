package com.project.back_end.services;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;

import com.project.back_end.DTO.AppointmentDTO;
import com.project.back_end.models.Appointment;
import com.project.back_end.models.Doctor;
import com.project.back_end.models.Patient;
import com.project.back_end.repo.AppointmentRepository;
import com.project.back_end.repo.DoctorRepository;
import com.project.back_end.repo.PatientRepository;

@org.springframework.stereotype.Service
public class AppointmentService {

    private static final Logger logger = LoggerFactory.getLogger(AppointmentService.class);

    private final AppointmentRepository appointmentRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final TokenService tokenService;
    private final Service service;

    public AppointmentService(
            AppointmentRepository appointmentRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            TokenService tokenService,
            Service service) {
        this.appointmentRepository = appointmentRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.tokenService = tokenService;
        this.service = service;
    }

    @Transactional
    public int bookAppointment(Appointment appointment) {
        if (appointment == null
                || appointment.getDoctor() == null
                || appointment.getDoctor().getId() == null
                || appointment.getPatient() == null
                || appointment.getPatient().getId() == null
                || appointment.getAppointmentTime() == null) {
            return 0;
        }

        try {
            Optional<Doctor> doctor = doctorRepository.findById(appointment.getDoctor().getId());
            Optional<Patient> patient = patientRepository.findById(appointment.getPatient().getId());
            if (doctor.isEmpty() || patient.isEmpty()) {
                return 0;
            }

            appointment.setDoctor(doctor.get());
            appointment.setPatient(patient.get());
            appointmentRepository.saveAndFlush(appointment);
            return 1;
        } catch (DataAccessException | IllegalArgumentException exception) {
            logger.error("Could not book appointment", exception);
            return 0;
        }
    }

    @Transactional
    public ResponseEntity<Map<String, String>> updateAppointment(Appointment appointment) {
        if (appointment == null || appointment.getId() == null
                || appointment.getPatient() == null || appointment.getPatient().getId() == null
                || appointment.getDoctor() == null || appointment.getDoctor().getId() == null
                || appointment.getAppointmentTime() == null) {
            return error(HttpStatus.BAD_REQUEST, "Appointment data is incomplete");
        }

        try {
            Optional<Appointment> existingResult = appointmentRepository.findById(appointment.getId());
            if (existingResult.isEmpty()) {
                return error(HttpStatus.NOT_FOUND, "Appointment not found");
            }

            Appointment existing = existingResult.get();
            if (!Objects.equals(existing.getPatient().getId(), appointment.getPatient().getId())) {
                return error(HttpStatus.FORBIDDEN, "You cannot update another patient's appointment");
            }

            Optional<Doctor> doctor = doctorRepository.findById(appointment.getDoctor().getId());
            if (doctor.isEmpty()) {
                return error(HttpStatus.NOT_FOUND, "Doctor not found");
            }

            if (service.validateAppointment(appointment) != 1) {
                return error(HttpStatus.BAD_REQUEST, "Appointment time is not available");
            }

            existing.setDoctor(doctor.get());
            existing.setAppointmentTime(appointment.getAppointmentTime());
            appointmentRepository.saveAndFlush(existing);
            return ResponseEntity.ok(Map.of("message", "Appointment updated successfully"));
        } catch (DataAccessException exception) {
            logger.error("Could not update appointment {}", appointment.getId(), exception);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Could not update appointment");
        }
    }

    @Transactional
    public ResponseEntity<Map<String, String>> cancelAppointment(long id, String token) {
        try {
            if (!tokenService.validateToken(token, "patient")) {
                return error(HttpStatus.UNAUTHORIZED, "Invalid or expired patient token");
            }

            Optional<Appointment> appointment = appointmentRepository.findById(id);
            if (appointment.isEmpty()) {
                return error(HttpStatus.NOT_FOUND, "Appointment not found");
            }

            String email = tokenService.extractIdentifier(token);
            Patient patient = patientRepository.findByEmail(email);
            if (patient == null
                    || !Objects.equals(appointment.get().getPatient().getId(), patient.getId())) {
                return error(HttpStatus.FORBIDDEN, "You cannot cancel another patient's appointment");
            }

            appointmentRepository.delete(appointment.get());
            return ResponseEntity.ok(Map.of("message", "Appointment canceled successfully"));
        } catch (DataAccessException exception) {
            logger.error("Could not cancel appointment {}", id, exception);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Could not cancel appointment");
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAppointment(String patientName, LocalDate date, String token) {
        if (date == null) {
            return Map.of("error", "Appointment date is required");
        }

        try {
            if (!tokenService.validateToken(token, "doctor")) {
                return Map.of("error", "Invalid or expired doctor token");
            }

            Doctor doctor = doctorRepository.findByEmail(tokenService.extractIdentifier(token));
            if (doctor == null) {
                return Map.of("error", "Doctor not found");
            }

            LocalDateTime start = date.atStartOfDay();
            LocalDateTime end = date.plusDays(1).atStartOfDay().minusNanos(1);
            String normalizedPatientName = patientName == null
                    || patientName.isBlank()
                    || "null".equalsIgnoreCase(patientName.trim())
                    ? null
                    : patientName.trim();
            List<Appointment> appointments = normalizedPatientName == null
                    ? appointmentRepository.findByDoctorIdAndAppointmentTimeBetween(
                            doctor.getId(), start, end)
                    : appointmentRepository.findByDoctorIdAndPatient_NameContainingIgnoreCaseAndAppointmentTimeBetween(
                            doctor.getId(), normalizedPatientName, start, end);

            List<AppointmentDTO> results = appointments.stream().map(appointment -> {
                LocalDateTime time = appointment.getAppointmentTime();
                return new AppointmentDTO(
                        appointment.getId(),
                        doctor.getId(),
                        doctor.getName(),
                        appointment.getPatient().getId(),
                        appointment.getPatient().getName(),
                        appointment.getPatient().getEmail(),
                        appointment.getPatient().getPhone(),
                        appointment.getPatient().getAddress(),
                        time,
                        appointment.getStatus(),
                        time.toLocalDate(),
                        time.toLocalTime(),
                        time.plusHours(1));
            }).toList();

            return Map.of("appointments", results);
        } catch (DataAccessException exception) {
            logger.error("Could not retrieve appointments for {}", date, exception);
            return Map.of("error", "Could not retrieve appointments");
        }
    }

    private ResponseEntity<Map<String, String>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
