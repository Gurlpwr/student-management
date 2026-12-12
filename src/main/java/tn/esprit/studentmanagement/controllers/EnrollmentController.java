package tn.esprit.studentmanagement.controllers;

import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.*;
import tn.esprit.studentmanagement.dto.EnrollmentRequest;
import tn.esprit.studentmanagement.dto.EnrollmentResponse;
import tn.esprit.studentmanagement.entities.Enrollment;
import tn.esprit.studentmanagement.mappers.EnrollmentMapper;
import tn.esprit.studentmanagement.services.IEnrollment;

import java.util.List;

@RestController
@RequestMapping("/Enrollment")
@CrossOrigin(origins = "http://localhost:4200")
@AllArgsConstructor
public class EnrollmentController {
    private final IEnrollment enrollmentService;
    private final EnrollmentMapper enrollmentMapper;

    @GetMapping("/getAllEnrollment")
    public List<EnrollmentResponse> getAllEnrollment() {
        return enrollmentService.getAllEnrollments().stream()
                .map(enrollmentMapper::toResponse)
                .toList();
    }

    @GetMapping("/getEnrollment/{id}")
    public EnrollmentResponse getEnrollment(@PathVariable Long id) {
        return enrollmentMapper.toResponse(enrollmentService.getEnrollmentById(id));
    }

    @PostMapping("/createEnrollment")
    public EnrollmentResponse createEnrollment(@RequestBody EnrollmentRequest request) {
        Enrollment saved = enrollmentService.saveEnrollment(enrollmentMapper.toEntity(request));
        return enrollmentMapper.toResponse(saved);
    }

    @PutMapping("/updateEnrollment")
    public EnrollmentResponse updateEnrollment(@RequestBody EnrollmentRequest request) {
        Enrollment saved = enrollmentService.saveEnrollment(enrollmentMapper.toEntity(request));
        return enrollmentMapper.toResponse(saved);
    }

    @DeleteMapping("/deleteEnrollment/{id}")
    public void deleteEnrollment(@PathVariable Long id) {
        enrollmentService.deleteEnrollment(id);
    }
}
