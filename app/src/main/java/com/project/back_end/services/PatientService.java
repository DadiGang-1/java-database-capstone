package com.project.back_end.services;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.back_end.DTO.AppointmentDTO;
import com.project.back_end.models.Appointment;
import com.project.back_end.models.Patient;
import com.project.back_end.repo.AppointmentRepository;
import com.project.back_end.repo.PatientRepository;

// 1. **Add @Service Annotation**:
//    - The `@Service` annotation is used to mark this class as a Spring service component. 
//    - It will be managed by Spring's container and used for business logic related to patients and appointments.
//    - Instruction: Ensure that the `@Service` annotation is applied above the class declaration.
@Service 
public class PatientService {

    private static final Logger logger = LoggerFactory.getLogger(PatientService.class);

    private final PatientRepository patientRepository;
    private final AppointmentRepository appointmentRepository;
    private final TokenService tokenService;

    // 2. **Constructor Injection for Dependencies**:
    //    - The `PatientService` class has dependencies on `PatientRepository`, `AppointmentRepository`, and `TokenService`.
    //    - These dependencies are injected via the constructor to maintain good practices of dependency injection and testing.
    //    - Instruction: Ensure constructor injection is used for all the required dependencies.
    public PatientService(
        PatientRepository patientRepository,
        AppointmentRepository appointmentRepository,
        TokenService tokenService) {
        this.patientRepository = patientRepository;
        this.appointmentRepository = appointmentRepository;
        this.tokenService = tokenService;
    }

    // 3. **createPatient Method**:
    //    - Creates a new patient in the database. It saves the patient object using the `PatientRepository`.
    //    - If the patient is successfully saved, the method returns `1`; otherwise, it logs the error and returns `0`.
    //    - Instruction: Ensure that error handling is done properly and exceptions are caught and logged appropriately.
    public int createPatient(Patient patient) {
        if (patient == null) {
            logger.warn("Cannot save a null patient");
            return 0;
        }

        try {
            patientRepository.saveAndFlush(patient);
            return 1;
        } catch (DataAccessException | IllegalArgumentException exception) {
            logger.error("Could not save patient", exception);
            return 0;
        }
    }

// 4. **getPatientAppointment Method**:
//    - Retrieves a list of appointments for a specific patient, based on their ID.
//    - The appointments are then converted into `AppointmentDTO` objects for easier consumption by the API client.
//    - This method is marked as `@Transactional` to ensure database consistency during the transaction.
//    - Instruction: Ensure that appointment data is properly converted into DTOs and the method handles errors gracefully.
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> getPatientAppointment(Long id, String token) {
        if (id == null) {
            return error(HttpStatus.BAD_REQUEST, "Patient ID is required");
        }

        try {
            if (!tokenService.validateToken(token, "patient")) {
                return error(HttpStatus.UNAUTHORIZED, "Invalid or expired patient token");
            }

            String email = tokenService.extractIdentifier(token);
            Patient patient = patientRepository.findByEmail(email);
            if (patient == null || !Objects.equals(patient.getId(), id)) {
                return error(HttpStatus.UNAUTHORIZED, "Token does not match the requested patient");
            }

            List<AppointmentDTO> appointments = toAppointmentDTOs(appointmentRepository.findByPatientId(id));
            return ResponseEntity.ok(Map.of("appointments", appointments));
        } catch (DataAccessException exception) {
            logger.error("Could not retrieve appointments for patient {}", id, exception);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Could not retrieve patient appointments");
        }
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> getPatientAppointmentsForDoctor(Long patientId, String token) {
        if (patientId == null) {
            return error(HttpStatus.BAD_REQUEST, "Patient ID is required");
        }

        try {
            if (!tokenService.validateToken(token, "doctor")) {
                return error(HttpStatus.UNAUTHORIZED, "Invalid or expired doctor token");
            }

            String doctorEmail = tokenService.extractIdentifier(token);
            List<AppointmentDTO> appointments = toAppointmentDTOs(
                    appointmentRepository.findByPatientIdAndDoctorEmail(patientId, doctorEmail));
            return ResponseEntity.ok(Map.of("appointments", appointments));
        } catch (DataAccessException exception) {
            logger.error("Could not retrieve appointments for patient {} and doctor", patientId, exception);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Could not retrieve patient appointments");
        }
    }

// 5. **filterByCondition Method**:
//    - Filters appointments for a patient based on the condition (e.g., "past" or "future").
//    - Retrieves appointments with a specific status (0 for future, 1 for past) for the patient.
//    - Converts the appointments into `AppointmentDTO` and returns them in the response.
//    - Instruction: Ensure the method correctly handles "past" and "future" conditions, and that invalid conditions are caught and returned as errors.
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> filterByCondition(String condition, Long id) {
        if (id == null) {
            return error(HttpStatus.BAD_REQUEST, "Patient ID is required");
        }

        Integer status = statusForCondition(condition);
        if (status == null) {
            return error(HttpStatus.BAD_REQUEST, "Condition must be 'past' or 'future'");
        }

        try {
            List<AppointmentDTO> appointments = toAppointmentDTOs(
                    appointmentRepository.findByPatient_IdAndStatusOrderByAppointmentTimeAsc(id, status));
            return ResponseEntity.ok(Map.of("appointments", appointments));
        } catch (DataAccessException exception) {
            logger.error("Could not filter appointments for patient {} by condition {}", id, condition, exception);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Could not filter patient appointments");
        }
    }

// 6. **filterByDoctor Method**:
//    - Filters appointments for a patient based on the doctor's name.
//    - It retrieves appointments where the doctor’s name matches the given value, and the patient ID matches the provided ID.
//    - Instruction: Ensure that the method correctly filters by doctor's name and patient ID and handles any errors or invalid cases.
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> filterByDoctor(String name, Long patientId) {
        if (patientId == null || name == null || name.isBlank()) {
            return error(HttpStatus.BAD_REQUEST, "Patient ID and doctor name are required");
        }

        try {
            List<AppointmentDTO> appointments = toAppointmentDTOs(
                    appointmentRepository.filterByDoctorNameAndPatientId(name.trim(), patientId));
            return ResponseEntity.ok(Map.of("appointments", appointments));
        } catch (DataAccessException exception) {
            logger.error("Could not filter appointments for patient {} by doctor {}", patientId, name, exception);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Could not filter patient appointments");
        }
    }

// 7. **filterByDoctorAndCondition Method**:
//    - Filters appointments based on both the doctor's name and the condition (past or future) for a specific patient.
//    - This method combines filtering by doctor name and appointment status (past or future).
//    - Converts the appointments into `AppointmentDTO` objects and returns them in the response.
//    - Instruction: Ensure that the filter handles both doctor name and condition properly, and catches errors for invalid input.
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> filterByDoctorAndCondition(String condition, String name, long patientId) {
        if (name == null || name.isBlank()) {
            return error(HttpStatus.BAD_REQUEST, "Doctor name is required");
        }

        Integer status = statusForCondition(condition);
        if (status == null) {
            return error(HttpStatus.BAD_REQUEST, "Condition must be 'past' or 'future'");
        }

        try {
            List<AppointmentDTO> appointments = toAppointmentDTOs(
                    appointmentRepository.filterByDoctorNameAndPatientIdAndStatus(
                            name.trim(), patientId, status));
            return ResponseEntity.ok(Map.of("appointments", appointments));
        } catch (DataAccessException exception) {
            logger.error("Could not filter appointments for patient {} by doctor {} and condition {}",
                    patientId, name, condition, exception);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Could not filter patient appointments");
        }
    }

// 8. **getPatientDetails Method**:
//    - Retrieves patient details using the `tokenService` to extract the patient's email from the provided token.
//    - Once the email is extracted, it fetches the corresponding patient from the `patientRepository`.
//    - It returns the patient's information in the response body.
    //    - Instruction: Make sure that the token extraction process works correctly and patient details are fetched properly based on the extracted email.
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> getPatientDetails(String token) {
        try {
            if (!tokenService.validateToken(token, "patient")) {
                return error(HttpStatus.UNAUTHORIZED, "Invalid or expired patient token");
            }

            String email = tokenService.extractIdentifier(token);
            Patient patient = patientRepository.findByEmail(email);
            if (patient == null) {
                return error(HttpStatus.NOT_FOUND, "Patient not found");
            }

            return ResponseEntity.ok(Map.of("patient", patient));
        } catch (DataAccessException exception) {
            logger.error("Could not retrieve patient details", exception);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Could not retrieve patient details");
        }
    }

// 9. **Handling Exceptions and Errors**:
//    - The service methods handle exceptions using try-catch blocks and log any issues that occur. If an error occurs during database operations, the service responds with appropriate HTTP status codes (e.g., `500 Internal Server Error`).
//    - Instruction: Ensure that error handling is consistent across the service, with proper logging and meaningful error messages returned to the client.

// 10. **Use of DTOs (Data Transfer Objects)**:
//    - The service uses `AppointmentDTO` to transfer appointment-related data between layers. This ensures that sensitive or unnecessary data (e.g., password or private patient information) is not exposed in the response.
//    - Instruction: Ensure that DTOs are used appropriately to limit the exposure of internal data and only send the relevant fields to the client.

    private Integer statusForCondition(String condition) {
        if (condition == null) {
            return null;
        }

        return switch (condition.trim().toLowerCase(Locale.ROOT)) {
            case "past" -> 1;
            case "future" -> 0;
            default -> null;
        };
    }

    private List<AppointmentDTO> toAppointmentDTOs(List<Appointment> appointments) {
        return appointments.stream()
                .map(appointment -> {
                    Patient patient = appointment.getPatient();
                    LocalDateTime appointmentTime = appointment.getAppointmentTime();
                    return new AppointmentDTO(
                            appointment.getId(),
                            appointment.getDoctor().getId(),
                            appointment.getDoctor().getName(),
                            patient.getId(),
                            patient.getName(),
                            patient.getEmail(),
                            patient.getPhone(),
                            patient.getAddress(),
                            appointmentTime,
                            appointment.getStatus(),
                            appointmentTime.toLocalDate(),
                            appointmentTime.toLocalTime(),
                            appointmentTime.plusHours(1));
                })
                .toList();
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }

}
