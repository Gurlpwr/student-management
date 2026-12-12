package tn.esprit.studentmanagement;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.studentmanagement.controllers.EnrollmentController;
import tn.esprit.studentmanagement.dto.EnrollmentRequest;
import tn.esprit.studentmanagement.dto.EnrollmentResponse;
import tn.esprit.studentmanagement.entities.Course;
import tn.esprit.studentmanagement.entities.Enrollment;
import tn.esprit.studentmanagement.entities.Status;
import tn.esprit.studentmanagement.entities.Student;
import tn.esprit.studentmanagement.mappers.EnrollmentMapper;
import tn.esprit.studentmanagement.services.IEnrollment;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnrollmentControllerTest {

    @Mock
    private IEnrollment enrollmentService;

    @Spy
    private EnrollmentMapper enrollmentMapper = new EnrollmentMapper();

    @InjectMocks
    private EnrollmentController controller;

    @Test
    void getAllEnrollmentReturnsResponses() {
        Student student = new Student();
        student.setIdStudent(10L);
        Course course = new Course();
        course.setIdCourse(20L);

        Enrollment entity = new Enrollment();
        entity.setIdEnrollment(1L);
        entity.setEnrollmentDate(LocalDate.of(2026, 12, 1));
        entity.setGrade(16.5);
        entity.setStatus(Status.ACTIVE);
        entity.setStudent(student);
        entity.setCourse(course);

        when(enrollmentService.getAllEnrollments()).thenReturn(List.of(entity));

        List<EnrollmentResponse> result = controller.getAllEnrollment();

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).getIdEnrollment());
        assertEquals(10L, result.get(0).getStudentId());
        assertEquals(20L, result.get(0).getCourseId());
        assertEquals(Status.ACTIVE, result.get(0).getStatus());
        verify(enrollmentService).getAllEnrollments();
    }

    @Test
    void createEnrollmentMapsRequestToEntityAndResponse() {
        EnrollmentRequest input = EnrollmentRequest.builder()
                .enrollmentDate(LocalDate.of(2026, 12, 1))
                .grade(18.0)
                .status(Status.ACTIVE)
                .studentId(10L)
                .courseId(20L)
                .build();

        Enrollment saved = enrollmentMapper.toEntity(input);
        saved.setIdEnrollment(5L);

        when(enrollmentService.saveEnrollment(any(Enrollment.class))).thenReturn(saved);

        EnrollmentResponse result = controller.createEnrollment(input);

        assertNotNull(result);
        assertEquals(5L, result.getIdEnrollment());
        assertEquals(10L, result.getStudentId());
        assertEquals(20L, result.getCourseId());
        assertEquals(18.0, result.getGrade());
        verify(enrollmentService).saveEnrollment(any(Enrollment.class));
    }
}
