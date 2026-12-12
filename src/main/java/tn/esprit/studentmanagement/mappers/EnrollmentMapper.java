package tn.esprit.studentmanagement.mappers;

import org.springframework.stereotype.Component;
import tn.esprit.studentmanagement.dto.EnrollmentRequest;
import tn.esprit.studentmanagement.dto.EnrollmentResponse;
import tn.esprit.studentmanagement.entities.Course;
import tn.esprit.studentmanagement.entities.Enrollment;
import tn.esprit.studentmanagement.entities.Student;

@Component
public class EnrollmentMapper {

    public EnrollmentResponse toResponse(Enrollment enrollment) {
        if (enrollment == null) {
            return null;
        }
        return EnrollmentResponse.builder()
                .idEnrollment(enrollment.getIdEnrollment())
                .enrollmentDate(enrollment.getEnrollmentDate())
                .grade(enrollment.getGrade())
                .status(enrollment.getStatus())
                .studentId(enrollment.getStudent() != null ? enrollment.getStudent().getIdStudent() : null)
                .courseId(enrollment.getCourse() != null ? enrollment.getCourse().getIdCourse() : null)
                .build();
    }

    public Enrollment toEntity(EnrollmentRequest request) {
        if (request == null) {
            return null;
        }
        Enrollment enrollment = new Enrollment();
        enrollment.setIdEnrollment(request.getIdEnrollment());
        enrollment.setEnrollmentDate(request.getEnrollmentDate());
        enrollment.setGrade(request.getGrade());
        enrollment.setStatus(request.getStatus());

        if (request.getStudentId() != null) {
            Student student = new Student();
            student.setIdStudent(request.getStudentId());
            enrollment.setStudent(student);
        }
        if (request.getCourseId() != null) {
            Course course = new Course();
            course.setIdCourse(request.getCourseId());
            enrollment.setCourse(course);
        }
        return enrollment;
    }
}
