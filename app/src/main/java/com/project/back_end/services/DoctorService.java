package com.project.back_end.services;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import com.project.back_end.DTO.Login;
import com.project.back_end.models.Appointment;
import com.project.back_end.models.Doctor;
import com.project.back_end.repo.AppointmentRepository;
import com.project.back_end.repo.DoctorRepository;

import org.springframework.transaction.annotation.Transactional;

// 1. **Add @Service Annotation**:
//    - This class should be annotated with `@Service` to indicate that it is a service layer class.
//    - The `@Service` annotation marks this class as a Spring-managed bean for business logic.
//    - Instruction: Add `@Service` above the class declaration.
// 2. **Constructor Injection for Dependencies**:
//    - The `DoctorService` class depends on `DoctorRepository`, `AppointmentRepository`, and `TokenService`.
//    - These dependencies should be injected via the constructor for proper dependency management.
//    - Instruction: Ensure constructor injection is used for injecting dependencies into the service.
@Service 
public class DoctorService {
    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;
    private final TokenService tokenService;

    public DoctorService(DoctorRepository doctorRepository, AppointmentRepository appointmentRepository, TokenService tokenService) {
        this.doctorRepository = doctorRepository;
        this.appointmentRepository = appointmentRepository;
        this.tokenService = tokenService;
    }


// 3. **Add @Transactional Annotation for Methods that Modify or Fetch Database Data**:
//    - Methods like `getDoctorAvailability`, `getDoctors`, `findDoctorByName`, `filterDoctorsBy*` should be annotated with `@Transactional`.
//    - The `@Transactional` annotation ensures that database operations are consistent and wrapped in a single transaction.
//    - Instruction: Add the `@Transactional` annotation above the methods that perform database operations or queries.

// 4. **getDoctorAvailability Method**:
//    - Retrieves the available time slots for a specific doctor on a particular date and filters out already booked slots.
//    - The method fetches all appointments for the doctor on the given date and calculates the availability by comparing against booked slots.
//    - Instruction: Ensure that the time slots are properly formatted and the available slots are correctly filtered.
    @Transactional(readOnly = true)
    public List<String> getDoctorAvailability(Long doctorId, LocalDate date) {
        Doctor doctor = doctorRepository.findById(doctorId).orElseThrow(() -> new IllegalArgumentException("Doctor not found"));

        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();

        Set<LocalTime> bookedTimes = appointmentRepository
            .findByDoctorIdAndAppointmentTimeBetween(doctorId, start, end)
            .stream()
            .map(a -> a.getAppointmentTime().toLocalTime())
            .collect(Collectors.toSet());

        return doctor.getAvailableTimes()
            .stream()
            .filter(slot -> !bookedTimes.contains(slotStartTime(slot)))
            .toList();
    }

    private LocalTime slotStartTime(String slot) {
        return LocalTime.parse(slot.split("-", 2)[0].trim());
    }

// 5. **saveDoctor Method**:
//    - Used to save a new doctor record in the database after checking if a doctor with the same email already exists.
//    - If a doctor with the same email is found, it returns `-1` to indicate conflict; `1` for success, and `0` for internal errors.
//    - Instruction: Ensure that the method correctly handles conflicts and exceptions when saving a doctor.
    public int saveDoctor(Doctor doctor) {
        if (doctorRepository.existsByEmail(doctor.getEmail())) {
            return -1; // Conflict: Doctor with the same email already exists
        }
        try {
            doctorRepository.save(doctor);
            return 1; // Success
        } catch (Exception e) {
            e.printStackTrace();
            return 0; // Internal error
        }
    }

// 6. **updateDoctor Method**:
//    - Updates an existing doctor's details in the database. If the doctor doesn't exist, it returns `-1`.
//    - Instruction: Make sure that the doctor exists before attempting to save the updated record and handle any errors properly.
    @Transactional
    public int updateDoctor(Doctor doctor) {
        try {
            Optional<Doctor> result = doctorRepository.findById(doctor.getId());
            if (result.isEmpty()) {
                return -1;
            }

            Doctor existing = result.get();
            existing.setName(doctor.getName());
            existing.setSpecialty(doctor.getSpecialty());
            existing.setPhone(doctor.getPhone());
            existing.setAvailableTimes(doctor.getAvailableTimes());

            doctorRepository.saveAndFlush(existing);
            return 1;
        } catch (Exception e) {
            return 0;
        }
    }

// 7. **getDoctors Method**:
//    - Fetches all doctors from the database. It is marked with `@Transactional` to ensure that the collection is properly loaded.
//    - Instruction: Ensure that the collection is eagerly loaded, especially if dealing with lazy-loaded relationships (e.g., available times). 
    @Transactional
    public List<Doctor> getDoctors() {
        return doctorRepository.findAll();
    }

// 8. **deleteDoctor Method**:
//    - Deletes a doctor from the system along with all appointments associated with that doctor.
//    - It returns `-1` if the doctor does not exist. Related appointments are deleted first in the same transaction.
    @Transactional
    public int deleteDoctor(Long id) {
        Optional<Doctor> result = doctorRepository.findById(id);
        if (result.isEmpty()) {
            return -1;
        }

        appointmentRepository.deleteAllByDoctorId(id);
        doctorRepository.delete(result.get());
        return 1;
    }

// 9. **validateDoctor Method**:
//    - Validates a doctor's login by checking if the email and password match an existing doctor record.
//    - It generates a token for the doctor if the login is successful, otherwise returns an error message.
//    - Instruction: Make sure to handle invalid login attempts and password mismatches properly with error responses.
    public ResponseEntity<Map<String, String>> validateDoctor(Login login) {
        if (login == null || login.getIdentifier() == null || login.getPassword() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Email or password incorrect"));
        }

        Doctor doctor = doctorRepository.findByEmail(login.getIdentifier());
        if (doctor == null || !login.getPassword().equals(doctor.getPassword())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Email or password incorrect"));
        }

        String token = tokenService.generateToken(doctor.getEmail());
        return ResponseEntity.ok(Map.of("message", "Success", "token", token));
    }

// 10. **findDoctorByName Method**:
//    - Finds doctors based on partial name matching and returns the list of doctors with their available times.
//    - This method is annotated with `@Transactional` to ensure that the database query and data retrieval are properly managed within a transaction.
//    - Instruction: Ensure that available times are eagerly loaded for the doctors.
    @Transactional
    public Map<String, Object> findDoctorByName(String name) {
        List<Doctor> doctors = doctorRepository.findByNameLike(name);
        return Map.of("found", doctors);
    }

// 11. **filterDoctorsByNameSpecilityandTime Method**:
//    - Filters doctors based on their name, specialty, and availability during a specific time (AM/PM).
//    - The method fetches doctors matching the name and specialty criteria, then filters them based on their availability during the specified time period.
//    - Instruction: Ensure proper filtering based on both the name and specialty as well as the specified time period.
    @Transactional
    public Map<String, Object> filterDoctorsByNameSpecilityandTime(String name, String specialty, String amOrPm) {
    List<Doctor> doctors =
            doctorRepository.findByNameContainingIgnoreCaseAndSpecialtyIgnoreCase(name, specialty);
    return Map.of("found", filterDoctorByTime(doctors, amOrPm));
    }

// 12. **filterDoctorByTime Method**:
//    - Filters a list of doctors based on whether their available times match the specified time period (AM/PM).
//    - This method processes a list of doctors and their available times to return those that fit the time criteria.
//    - Instruction: Ensure that the time filtering logic correctly handles both AM and PM time slots and edge cases.

// 13. **filterDoctorByNameAndTime Method**:
//    - Filters doctors based on their name and the specified time period (AM/PM).
//    - Fetches doctors based on partial name matching and filters the results to include only those available during the specified time period.
//    - Instruction: Ensure that the method correctly filters doctors based on the given name and time of day (AM/PM).
    @Transactional
    public Map<String, Object> filterDoctorByNameAndTime(String name, String amOrPm) {
        List<Doctor> doctors = doctorRepository.findByNameLike(name);
        return Map.of("found", filterDoctorByTime(doctors, amOrPm));
    }

// 14. **filterDoctorByNameAndSpecility Method**:
//    - Filters doctors by name and specialty.
//    - It ensures that the resulting list of doctors matches both the name (case-insensitive) and the specified specialty.
//    - Instruction: Ensure that both name and specialty are considered when filtering doctors.
    @Transactional
    public Map<String, Object> filterDoctorByNameAndSpecility(String name, String specialty) {
        List<Doctor> doctors =
                doctorRepository.findByNameContainingIgnoreCaseAndSpecialtyIgnoreCase(name, specialty);
        return Map.of("found", doctors);
    }

// 15. **filterDoctorByTimeAndSpecility Method**:
//    - Filters doctors based on their specialty and availability during a specific time period (AM/PM).
//    - Fetches doctors based on the specified specialty and filters them based on their available time slots for AM/PM.
//    - Instruction: Ensure the time filtering is accurately applied based on the given specialty and time period (AM/PM).
    @Transactional
    public Map<String, Object> filterDoctorByTimeAndSpecility(String specialty, String amOrPm) {
        List<Doctor> doctors = doctorRepository.findBySpecialtyIgnoreCase(specialty);
        return Map.of("found", filterDoctorByTime(doctors, amOrPm));
    }

// 16. **filterDoctorBySpecility Method**:
//    - Filters doctors based on their specialty.
//    - This method fetches all doctors matching the specified specialty and returns them.
//    - Instruction: Make sure the filtering logic works for case-insensitive specialty matching.
    @Transactional
    public Map<String, Object> filterDoctorBySpecility(String specialty) {
        List<Doctor> doctors = doctorRepository.findBySpecialtyIgnoreCase(specialty);
        return Map.of("found", doctors);
    }

// 17. **filterDoctorsByTime Method**:
//    - Filters all doctors based on their availability during a specific time period (AM/PM).
//    - The method checks all doctors' available times and returns those available during the specified time period.
//    - Instruction: Ensure proper filtering logic to handle AM/PM time periods.
    @Transactional
    public Map<String, Object> filterDoctorsByTime(String amOrPm) {
        List<Doctor> doctors = doctorRepository.findAll();
        return Map.of("found", filterDoctorByTime(doctors, amOrPm));
    }

    private List<Doctor> filterDoctorByTime(List<Doctor> doctors, String timeFilter) {
        String period = timeFilter == null ? "" : timeFilter.trim().toUpperCase(Locale.ROOT);
        if (period.equals("AM") || period.equals("PM")) {
            LocalTime periodStart = period.equals("AM") ? LocalTime.MIN : LocalTime.NOON;
            LocalTime periodEnd = period.equals("AM") ? LocalTime.NOON : LocalTime.MAX;

            return doctors.stream()
                    .filter(doctor -> doctor.getAvailableTimes() != null
                            && doctor.getAvailableTimes().stream()
                                    .anyMatch(slot -> overlapsPeriod(slot, periodStart, periodEnd)))
                    .collect(Collectors.toList());
        }

        LocalTime[] requestedTime = parseTimeSlot(period);
        return doctors.stream()
                .filter(doctor -> doctor.getAvailableTimes() != null
                        && doctor.getAvailableTimes().stream()
                                .anyMatch(slot -> matchesTimeSlot(slot, requestedTime)))
                .collect(Collectors.toList());
    }

    private boolean overlapsPeriod(String slot, LocalTime periodStart, LocalTime periodEnd) {
        LocalTime[] slotRange = parseTimeSlot(slot);
        return slotRange[0].isBefore(periodEnd) && slotRange[1].isAfter(periodStart);
    }

    private boolean matchesTimeSlot(String slot, LocalTime[] requestedTime) {
        LocalTime[] slotRange = parseTimeSlot(slot);
        return slotRange[0].equals(requestedTime[0]) && slotRange[1].equals(requestedTime[1]);
    }

    private LocalTime[] parseTimeSlot(String slot) {
        if (slot == null) {
            throw new IllegalArgumentException("Doctor availability slot must not be null");
        }

        String[] times = slot.split("-", 2);
        if (times.length != 2) {
            throw new IllegalArgumentException("Availability slot must use the HH:mm-HH:mm format: " + slot);
        }

        final LocalTime start;
        final LocalTime end;
        try {
            start = LocalTime.parse(times[0].trim());
            end = LocalTime.parse(times[1].trim());
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Invalid doctor availability slot: " + slot, exception);
        }

        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Availability slot end must be after its start: " + slot);
        }
        return new LocalTime[] { start, end };
    }
   
}
