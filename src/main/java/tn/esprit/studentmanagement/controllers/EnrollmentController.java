package tn.esprit.studentmanagement.controllers;

import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.*;
import tn.esprit.studentmanagement.dto.EnrollmentDTO;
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
    public List<EnrollmentDTO> getAllEnrollment() {
        return enrollmentService.getAllEnrollments().stream()
                .map(enrollmentMapper::toDto)
                .toList();
    }

    @GetMapping("/getEnrollment/{id}")
    public EnrollmentDTO getEnrollment(@PathVariable Long id) {
        return enrollmentMapper.toDto(enrollmentService.getEnrollmentById(id));
    }

    @PostMapping("/createEnrollment")
    public EnrollmentDTO createEnrollment(@RequestBody EnrollmentDTO enrollmentDto) {
        Enrollment saved = enrollmentService.saveEnrollment(enrollmentMapper.toEntity(enrollmentDto));
        return enrollmentMapper.toDto(saved);
    }

    @PutMapping("/updateEnrollment")
    public EnrollmentDTO updateEnrollment(@RequestBody EnrollmentDTO enrollmentDto) {
        Enrollment saved = enrollmentService.saveEnrollment(enrollmentMapper.toEntity(enrollmentDto));
        return enrollmentMapper.toDto(saved);
    }

    @DeleteMapping("/deleteEnrollment/{id}")
    public void deleteEnrollment(@PathVariable Long id) {
        enrollmentService.deleteEnrollment(id);
    }
}
