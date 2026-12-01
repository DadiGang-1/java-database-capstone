package com.project.back_end.services;

import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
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
import io.jsonwebtoken.JwtException;

@org.springframework.stereotype.Service
public class Service {

    private static final Logger logger = LoggerFactory.getLogger(Service.class);
    private static final Set<String> USER_ROLES = Set.of("admin", "doctor", "patient");

    private final TokenService tokenService;
    private final AdminRepository adminRepository;
    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;
    private final DoctorService doctorService;
    private final PatientService patientService;

    public Service(
            TokenService tokenService,
            AdminRepository adminRepository,
            DoctorRepository doctorRepository,
            PatientRepository patientRepository,
            DoctorService doctorService,
            PatientService patientService) {
        this.tokenService = tokenService;
        this.adminRepository = adminRepository;
        this.doctorRepository = doctorRepository;
        this.patientRepository = patientRepository;
        this.doctorService = doctorService;
        this.patientService = patientService;
    }

    public ResponseEntity<Map<String, String>> validateToken(String token, String user) {
        String role = normalizeFilter(user);
        if (role != null) {
            role = role.toLowerCase(Locale.ROOT);
        }
        if (role == null || !USER_ROLES.contains(role)) {
            return ResponseEntity.badRequest().body(Map.of("error", "A valid user role is required"));
        }

        try {
            if (!tokenService.validateToken(token, role)) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("error", "Invalid or expired token"));
            }

            return ResponseEntity.ok(Map.of("message", "Token is valid"));
        } catch (DataAccessException exception) {
            logger.error("Could not validate {} token", role, exception);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Could not validate token"));
        }
    }

    public ResponseEntity<Map<String, String>> validateAdmin(Admin receivedAdmin) {
        if (receivedAdmin == null
                || receivedAdmin.getUsername() == null
                || receivedAdmin.getUsername().isBlank()
                || receivedAdmin.getPassword() == null) {
            return unauthorizedCredentials();
        }

        try {
            Admin admin = adminRepository.findByUsername(receivedAdmin.getUsername().trim());
            if (admin == null || !receivedAdmin.getPassword().equals(admin.getPassword())) {
                return unauthorizedCredentials();
            }

            String token = tokenService.generateToken(admin.getUsername());
            return ResponseEntity.ok(Map.of("message", "Success", "token", token));
        } catch (DataAccessException | JwtException exception) {
            logger.error("Could not validate admin credentials", exception);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Could not validate admin credentials"));
        }
    }

    public Map<String, Object> filterDoctor(String name, String specialty, String time) {
        String doctorName = normalizeFilter(name);
        String doctorSpecialty = normalizeFilter(specialty);
        String availableTime = normalizeFilter(time);

        if (availableTime != null
                && !availableTime.equalsIgnoreCase("AM")
                && !availableTime.equalsIgnoreCase("PM")
                && !availableTime.matches("\\d{2}:\\d{2}-\\d{2}:\\d{2}")) {
            return Map.of("error", "Time must be AM, PM, or HH:mm-HH:mm");
        }

        Map<String, Object> result;
        if (doctorName != null && doctorSpecialty != null && availableTime != null) {
            result = doctorService.filterDoctorsByNameSpecilityandTime(
                    doctorName, doctorSpecialty, availableTime);
        } else if (doctorName != null && doctorSpecialty != null) {
            result = doctorService.filterDoctorByNameAndSpecility(doctorName, doctorSpecialty);
        } else if (doctorName != null && availableTime != null) {
            result = doctorService.filterDoctorByNameAndTime(doctorName, availableTime);
        } else if (doctorSpecialty != null && availableTime != null) {
            result = doctorService.filterDoctorByTimeAndSpecility(doctorSpecialty, availableTime);
        } else if (doctorName != null) {
            result = doctorService.findDoctorByName(doctorName);
        } else if (doctorSpecialty != null) {
            result = doctorService.filterDoctorBySpecility(doctorSpecialty);
        } else if (availableTime != null) {
            result = doctorService.filterDoctorsByTime(availableTime);
        } else {
            return Map.of("doctors", doctorService.getDoctors());
        }

        return Map.of("doctors", result.get("found"));
    }

    public int validateAppointment(Appointment appointment) {
        if (appointment == null
                || appointment.getDoctor() == null
                || appointment.getDoctor().getId() == null
                || appointment.getAppointmentTime() == null) {
            return 0;
        }

        Long doctorId = appointment.getDoctor().getId();
        Optional<Doctor> doctor = doctorRepository.findById(doctorId);
        if (doctor.isEmpty()) {
            return -1;
        }

        LocalTime requestedTime = appointment.getAppointmentTime().toLocalTime();
        List<String> availableTimes = doctorService.getDoctorAvailability(
                doctorId, appointment.getAppointmentTime().toLocalDate());

        return availableTimes.stream()
                .map(slot -> LocalTime.parse(slot.split("-", 2)[0].trim()))
                .anyMatch(requestedTime::equals) ? 1 : 0;
    }

    public boolean validatePatient(Patient patient) {
        if (patient == null
                || patient.getEmail() == null || patient.getEmail().isBlank()
                || patient.getPhone() == null || patient.getPhone().isBlank()) {
            return false;
        }

        return patientRepository.findByEmailOrPhone(patient.getEmail().trim(), patient.getPhone().trim()) == null;
    }

    public ResponseEntity<Map<String, String>> validatePatientLogin(Login login) {
        if (login == null || login.getIdentifier() == null || login.getPassword() == null) {
            return unauthorizedCredentials();
        }

        try {
            Patient patient = patientRepository.findByEmail(login.getIdentifier().trim());
            if (patient == null || !login.getPassword().equals(patient.getPassword())) {
                return unauthorizedCredentials();
            }

            String token = tokenService.generateToken(patient.getEmail());
            return ResponseEntity.ok(Map.of("message", "Success", "token", token));
        } catch (DataAccessException | JwtException exception) {
            logger.error("Could not validate patient credentials", exception);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Could not validate patient credentials"));
        }
    }

    public ResponseEntity<Map<String, Object>> filterPatient(String condition, String name, String token) {
        try {
            if (!tokenService.validateToken(token, "patient")) {
                return dataError(HttpStatus.UNAUTHORIZED, "Invalid or expired patient token");
            }

            Patient patient = patientRepository.findByEmail(tokenService.extractIdentifier(token));
            if (patient == null || patient.getId() == null) {
                return dataError(HttpStatus.UNAUTHORIZED, "Patient associated with token was not found");
            }

            String appointmentCondition = normalizeFilter(condition);
            if (appointmentCondition != null && appointmentCondition.equalsIgnoreCase("allAppointments")) {
                appointmentCondition = null;
            }
            String doctorName = normalizeFilter(name);

            if (appointmentCondition != null
                    && !appointmentCondition.equalsIgnoreCase("past")
                    && !appointmentCondition.equalsIgnoreCase("future")) {
                return dataError(HttpStatus.BAD_REQUEST, "Condition must be past or future");
            }

            if (appointmentCondition != null && doctorName != null) {
                return patientService.filterByDoctorAndCondition(
                        appointmentCondition, doctorName, patient.getId());
            }
            if (appointmentCondition != null) {
                return patientService.filterByCondition(appointmentCondition, patient.getId());
            }
            if (doctorName != null) {
                return patientService.filterByDoctor(doctorName, patient.getId());
            }

            return patientService.getPatientAppointment(patient.getId(), token);
        } catch (DataAccessException exception) {
            logger.error("Could not filter appointments for patient", exception);
            return dataError(HttpStatus.INTERNAL_SERVER_ERROR, "Could not filter patient appointments");
        }
    }

    private String normalizeFilter(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim();
        if (normalized.equalsIgnoreCase("null") || normalized.equalsIgnoreCase("undefined")) {
            return null;
        }
        return normalized;
    }

    private ResponseEntity<Map<String, String>> unauthorizedCredentials() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Username/email or password incorrect"));
    }

    private ResponseEntity<Map<String, Object>> dataError(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
