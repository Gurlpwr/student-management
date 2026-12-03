package tn.esprit.studentmanagement.mappers;

import org.springframework.stereotype.Component;
import tn.esprit.studentmanagement.dto.GradeResponse;
import tn.esprit.studentmanagement.entities.Course;
import tn.esprit.studentmanagement.entities.Grade;
import tn.esprit.studentmanagement.entities.Student;

@Component
public class GradeMapper {

    public GradeResponse toResponse(Grade grade) {
        Student student = grade.getStudent();
        Course course = grade.getCourse();
        double maxScore = grade.getMaxScore() != null && grade.getMaxScore() > 0 ? grade.getMaxScore() : 20.0;
        double normalized = roundTwoDecimals((grade.getScore() / maxScore) * 20.0);
        String studentName = buildStudentName(student);

        return new GradeResponse(
                grade.getIdGrade(),
                student.getIdStudent(),
                studentName,
                course.getIdCourse(),
                course.getCode(),
                course.getName(),
                course.getCredit(),
                grade.getScore(),
                maxScore,
                normalized,
                grade.getCoefficient(),
                grade.getExamType(),
                grade.getSemester(),
                grade.getGradedDate(),
                grade.getRemarks()
        );
    }

    public String buildStudentName(Student student) {
        String first = student.getFirstName() != null ? student.getFirstName().strip() : "";
        String last = student.getLastName() != null ? student.getLastName().strip() : "";
        String full = (first + " " + last).strip();
        return full.isEmpty() ? "Student #" + student.getIdStudent() : full;
    }

    public double roundTwoDecimals(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
