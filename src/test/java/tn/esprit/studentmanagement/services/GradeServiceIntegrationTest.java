package tn.esprit.studentmanagement.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.studentmanagement.dto.GradeRequest;
import tn.esprit.studentmanagement.dto.GradeResponse;
import tn.esprit.studentmanagement.dto.StudentGpaResponse;
import tn.esprit.studentmanagement.entities.Course;
import tn.esprit.studentmanagement.entities.ExamType;
import tn.esprit.studentmanagement.entities.Student;
import tn.esprit.studentmanagement.exceptions.GradeNotFoundException;
import tn.esprit.studentmanagement.exceptions.InvalidGradeException;
import tn.esprit.studentmanagement.repositories.CourseRepository;
import tn.esprit.studentmanagement.repositories.StudentRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Tests d'integration SANS mock : vraie base H2, vrais repositories. */
@SpringBootTest
@Transactional
class GradeServiceIntegrationTest {

    @Autowired
    private GradeService gradeService;
    @Autowired
    private StudentRepository studentRepository;
    @Autowired
    private CourseRepository courseRepository;

    private Student student;
    private Course course;

    @BeforeEach
    void setUp() {
        student = new Student();
        student.setFirstName("Amine");
        student.setLastName("Ben Ali");
        student.setEmail("amine@test.tn");
        student = studentRepository.save(student);

        course = new Course();
        course.setName("DevOps");
        course.setCode("DEV101");
        course.setCredit(3);
        course = courseRepository.save(course);
    }

    private GradeRequest request(double score) {
        return new GradeRequest(student.getIdStudent(), course.getIdCourse(), score, 20.0, 1.0,
                ExamType.FINAL, "S1", null, "ok");
    }

    @Test
    void createAndGetGrade_persistsInDatabase() {
        GradeResponse created = gradeService.createGrade(request(15.0));

        GradeResponse found = gradeService.getGradeById(created.idGrade());

        assertThat(found.score()).isEqualTo(15.0);
        assertThat(gradeService.getAllGrades()).hasSize(1);
        assertThat(gradeService.getGradesByStudent(student.getIdStudent())).hasSize(1);
        assertThat(gradeService.getGradesByCourse(course.getIdCourse())).hasSize(1);
    }

    @Test
    void updateGrade_changesScore() {
        GradeResponse created = gradeService.createGrade(request(10.0));

        GradeResponse updated = gradeService.updateGrade(created.idGrade(), request(18.0));

        assertThat(updated.score()).isEqualTo(18.0);
    }

    @Test
    void deleteGrade_thenNotFound() {
        GradeResponse created = gradeService.createGrade(request(12.0));

        Long id = created.idGrade();
        gradeService.deleteGrade(id);

        assertThatThrownBy(() -> gradeService.getGradeById(id))
                .isInstanceOf(GradeNotFoundException.class);
    }

    @Test
    void createGrade_withInvalidScore_throws() {
        GradeRequest invalid = request(25.0);

        assertThatThrownBy(() -> gradeService.createGrade(invalid))
                .isInstanceOf(InvalidGradeException.class);
    }

    @Test
    void computeGpa_withRealData() {
        gradeService.createGrade(request(16.0));

        StudentGpaResponse gpa = gradeService.computeStudentGpa(student.getIdStudent(), "S1");

        assertThat(gpa.overallAverageOutOf20()).isEqualTo(16.0);
        assertThat(gpa.totalCoursesEvaluated()).isEqualTo(1);
    }

    @Test
    void computeGpa_withoutGrades_returnsNoGrades() {
        StudentGpaResponse gpa = gradeService.computeStudentGpa(student.getIdStudent(), null);

        assertThat(gpa.standing()).isEqualTo("NO_GRADES");
    }
}
