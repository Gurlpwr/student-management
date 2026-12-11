package tn.esprit.studentmanagement.mappers;

import org.springframework.stereotype.Component;
import tn.esprit.studentmanagement.dto.EnrollmentDTO;
import tn.esprit.studentmanagement.entities.Course;
import tn.esprit.studentmanagement.entities.Enrollment;
import tn.esprit.studentmanagement.entities.Student;

@Component
public class EnrollmentMapper {

    public EnrollmentDTO toDto(Enrollment enrollment) {
        if (enrollment == null) {
            return null;
        }
        return EnrollmentDTO.builder()
                .idEnrollment(enrollment.getIdEnrollment())
                .enrollmentDate(enrollment.getEnrollmentDate())
                .grade(enrollment.getGrade())
                .status(enrollment.getStatus())
                .studentId(enrollment.getStudent() != null ? enrollment.getStudent().getIdStudent() : null)
                .courseId(enrollment.getCourse() != null ? enrollment.getCourse().getIdCourse() : null)
                .build();
    }

    public Enrollment toEntity(EnrollmentDTO dto) {
        if (dto == null) {
            return null;
        }
        Enrollment enrollment = new Enrollment();
        enrollment.setIdEnrollment(dto.getIdEnrollment());
        enrollment.setEnrollmentDate(dto.getEnrollmentDate());
        enrollment.setGrade(dto.getGrade());
        enrollment.setStatus(dto.getStatus());

        if (dto.getStudentId() != null) {
            Student student = new Student();
            student.setIdStudent(dto.getStudentId());
            enrollment.setStudent(student);
        }
        if (dto.getCourseId() != null) {
            Course course = new Course();
            course.setIdCourse(dto.getCourseId());
            enrollment.setCourse(course);
        }
        return enrollment;
    }
}
