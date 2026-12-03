package tn.esprit.studentmanagement.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.studentmanagement.dto.GradeRequest;
import tn.esprit.studentmanagement.dto.GradeResponse;
import tn.esprit.studentmanagement.dto.StudentGpaResponse;
import tn.esprit.studentmanagement.entities.Course;
import tn.esprit.studentmanagement.entities.ExamType;
import tn.esprit.studentmanagement.entities.Grade;
import tn.esprit.studentmanagement.entities.Student;
import tn.esprit.studentmanagement.exceptions.GradeNotFoundException;
import tn.esprit.studentmanagement.exceptions.InvalidGradeException;
import tn.esprit.studentmanagement.mappers.GradeMapper;
import tn.esprit.studentmanagement.repositories.CourseRepository;
import tn.esprit.studentmanagement.repositories.GradeRepository;
import tn.esprit.studentmanagement.repositories.StudentRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GradeServiceTest {

    @Mock
    private GradeRepository gradeRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private CourseRepository courseRepository;

    private GradeService gradeService;

    private Student student;
    private Course devopsCourse;
    private Course mathCourse;

    @BeforeEach
    void setUp() {
        gradeService = new GradeService(gradeRepository, studentRepository, courseRepository, new GradeMapper());

        student = new Student();
        student.setIdStudent(1L);
        student.setFirstName("Yasmine");
        student.setLastName("Ben Ali");

        devopsCourse = new Course();
        devopsCourse.setIdCourse(10L);
        devopsCourse.setCode("DEV101");
        devopsCourse.setName("DevOps");
        devopsCourse.setCredit(4);

        mathCourse = new Course();
        mathCourse.setIdCourse(20L);
        mathCourse.setCode("MAT201");
        mathCourse.setName("Linear Algebra");
        mathCourse.setCredit(2);
    }

    private Grade buildGrade(Long id, Course course, double score, double maxScore, double coeff, ExamType type, String semester) {
        Grade grade = new Grade();
        grade.setIdGrade(id);
        grade.setStudent(student);
        grade.setCourse(course);
        grade.setScore(score);
        grade.setMaxScore(maxScore);
        grade.setCoefficient(coeff);
        grade.setExamType(type);
        grade.setSemester(semester);
        grade.setGradedDate(LocalDate.of(2026, 12, 1));
        grade.setRemarks("Good");
        return grade;
    }

    @Test
    void createGradeSavesAndMapsResponse() {
        GradeRequest request = new GradeRequest(
                1L, 10L, 16.0, 20.0, 2.0,
                ExamType.FINAL, " S1 ", LocalDate.of(2026, 12, 1), " Great work "
        );
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepository.findById(10L)).thenReturn(Optional.of(devopsCourse));
        when(gradeRepository.save(any(Grade.class))).thenAnswer(inv -> {
            Grade saved = inv.getArgument(0);
            saved.setIdGrade(100L);
            return saved;
        });

        GradeResponse response = gradeService.createGrade(request);

        assertThat(response.idGrade()).isEqualTo(100L);
        assertThat(response.studentName()).isEqualTo("Yasmine Ben Ali");
        assertThat(response.courseCode()).isEqualTo("DEV101");
        assertThat(response.normalizedScoreOutOf20()).isEqualTo(16.0);
        assertThat(response.semester()).isEqualTo("S1");
        assertThat(response.remarks()).isEqualTo("Great work");
    }

    @Test
    void createGradeUsesDefaultsForOptionalFields() {
        GradeRequest request = new GradeRequest(1L, 10L, 15.0, null, null, null, null, null, null);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepository.findById(10L)).thenReturn(Optional.of(devopsCourse));
        when(gradeRepository.save(any(Grade.class))).thenAnswer(inv -> {
            Grade saved = inv.getArgument(0);
            saved.setIdGrade(101L);
            return saved;
        });

        GradeResponse response = gradeService.createGrade(request);

        assertThat(response.maxScore()).isEqualTo(20.0);
        assertThat(response.coefficient()).isEqualTo(1.0);
        assertThat(response.examType()).isEqualTo(ExamType.FINAL);
        assertThat(response.semester()).isEqualTo("S1");
        assertThat(response.gradedDate()).isNotNull();
    }

    @Test
    void createGradeRejectsInvalidScoreAndMissingIds() {
        assertThatThrownBy(() -> gradeService.createGrade(null))
                .isInstanceOf(InvalidGradeException.class);
        assertThatThrownBy(() -> gradeService.createGrade(new GradeRequest(null, 10L, 12.0, 20.0, 1.0, ExamType.QUIZ, "S1", null, null)))
                .isInstanceOf(InvalidGradeException.class);
        assertThatThrownBy(() -> gradeService.createGrade(new GradeRequest(1L, null, 12.0, 20.0, 1.0, ExamType.QUIZ, "S1", null, null)))
                .isInstanceOf(InvalidGradeException.class);
        assertThatThrownBy(() -> gradeService.createGrade(new GradeRequest(1L, 10L, 25.0, 20.0, 1.0, ExamType.QUIZ, "S1", null, null)))
                .isInstanceOf(InvalidGradeException.class);
        assertThatThrownBy(() -> gradeService.createGrade(new GradeRequest(1L, 10L, -1.0, 20.0, 1.0, ExamType.QUIZ, "S1", null, null)))
                .isInstanceOf(InvalidGradeException.class);
        assertThatThrownBy(() -> gradeService.createGrade(new GradeRequest(1L, 10L, 12.0, 0.0, 1.0, ExamType.QUIZ, "S1", null, null)))
                .isInstanceOf(InvalidGradeException.class);
        assertThatThrownBy(() -> gradeService.createGrade(new GradeRequest(1L, 10L, 12.0, 20.0, 0.0, ExamType.QUIZ, "S1", null, null)))
                .isInstanceOf(InvalidGradeException.class);
    }

    @Test
    void createGradeThrowsWhenStudentOrCourseMissing() {
        GradeRequest request = new GradeRequest(99L, 10L, 14.0, 20.0, 1.0, ExamType.MIDTERM, "S1", null, null);
        when(studentRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> gradeService.createGrade(request))
                .isInstanceOf(GradeNotFoundException.class);

        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepository.findById(999L)).thenReturn(Optional.empty());

        GradeRequest missingCourse = new GradeRequest(1L, 999L, 14.0, 20.0, 1.0, ExamType.MIDTERM, "S1", null, null);
        assertThatThrownBy(() -> gradeService.createGrade(missingCourse))
                .isInstanceOf(GradeNotFoundException.class);
    }

    @Test
    void getAllAndByIdAndFiltersReturnMappedGrades() {
        Grade g1 = buildGrade(1L, devopsCourse, 16.0, 20.0, 1.0, ExamType.FINAL, "S1");
        when(gradeRepository.findAll()).thenReturn(List.of(g1));
        when(gradeRepository.findById(1L)).thenReturn(Optional.of(g1));
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(gradeRepository.findByStudentIdStudent(1L)).thenReturn(List.of(g1));
        when(courseRepository.findById(10L)).thenReturn(Optional.of(devopsCourse));
        when(gradeRepository.findByCourseIdCourse(10L)).thenReturn(List.of(g1));

        assertThat(gradeService.getAllGrades()).hasSize(1);
        assertThat(gradeService.getGradeById(1L).idGrade()).isEqualTo(1L);
        assertThat(gradeService.getGradesByStudent(1L)).hasSize(1);
        assertThat(gradeService.getGradesByCourse(10L)).hasSize(1);
    }

    @Test
    void getByIdThrowsWhenMissing() {
        when(gradeRepository.findById(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> gradeService.getGradeById(404L))
                .isInstanceOf(GradeNotFoundException.class);
    }

    @Test
    void updateAndDeleteGradeWork() {
        Grade existing = buildGrade(1L, devopsCourse, 12.0, 20.0, 1.0, ExamType.MIDTERM, "S1");
        when(gradeRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepository.findById(10L)).thenReturn(Optional.of(devopsCourse));
        when(gradeRepository.save(existing)).thenReturn(existing);

        GradeRequest update = new GradeRequest(1L, 10L, 18.0, 20.0, 2.0, ExamType.FINAL, "S1", LocalDate.of(2026, 12, 2), "Improved");
        GradeResponse updated = gradeService.updateGrade(1L, update);

        assertThat(updated.score()).isEqualTo(18.0);
        assertThat(updated.examType()).isEqualTo(ExamType.FINAL);

        gradeService.deleteGrade(1L);
        verify(gradeRepository).delete(existing);
    }

    @Test
    void computeStudentGpaCalculatesWeightedCourseAveragesAndCredits() {
        // DevOps (4 credits): Midterm 14/20 (coeff 1) + Final 90/100=18/20 (coeff 2) => (14 + 36)/3 = 16.67 => GPA 4.0 (passed)
        // Math (2 credits): Final 8/20 (coeff 1) => 8.0 => GPA 0.0 (failed)
        // Overall average: (16.67*4 + 8.0*2) / 6 = 13.78 => GOOD
        // Overall GPA: (4.0*4 + 0.0*2) / 6 = 2.67
        Grade devopsMidterm = buildGrade(1L, devopsCourse, 14.0, 20.0, 1.0, ExamType.MIDTERM, "S1");
        Grade devopsFinal = buildGrade(2L, devopsCourse, 90.0, 100.0, 2.0, ExamType.FINAL, "S1");
        Grade mathFinal = buildGrade(3L, mathCourse, 8.0, 20.0, 1.0, ExamType.FINAL, "S1");

        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(gradeRepository.findByStudentIdStudentAndSemesterIgnoreCase(1L, "S1"))
                .thenReturn(List.of(devopsMidterm, devopsFinal, mathFinal));

        StudentGpaResponse result = gradeService.computeStudentGpa(1L, " S1 ");

        assertThat(result.studentId()).isEqualTo(1L);
        assertThat(result.semester()).isEqualTo("S1");
        assertThat(result.totalCoursesEvaluated()).isEqualTo(2);
        assertThat(result.totalCreditsAttempted()).isEqualTo(6);
        assertThat(result.totalCreditsEarned()).isEqualTo(4);
        assertThat(result.overallAverageOutOf20()).isEqualTo(13.78);
        assertThat(result.gpa()).isEqualTo(2.67);
        assertThat(result.standing()).isEqualTo("GOOD");
        assertThat(result.courseResults()).hasSize(2);
        assertThat(result.courseResults().get(0).passed()).isTrue();
        assertThat(result.courseResults().get(1).passed()).isFalse();
    }

    @Test
    void computeStudentGpaHandlesEmptyGrades() {
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(gradeRepository.findByStudentIdStudent(1L)).thenReturn(List.of());

        StudentGpaResponse result = gradeService.computeStudentGpa(1L, null);

        assertThat(result.semester()).isEqualTo("ALL");
        assertThat(result.totalCoursesEvaluated()).isZero();
        assertThat(result.gpa()).isZero();
        assertThat(result.standing()).isEqualTo("NO_GRADES");
        assertThat(result.courseResults()).isEmpty();
    }

    @Test
    void computeStudentGpaHandlesAllStandingTiers() {
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));

        when(gradeRepository.findByStudentIdStudent(1L)).thenReturn(List.of(
                buildGrade(1L, devopsCourse, 17.0, 20.0, 1.0, ExamType.FINAL, "S1")
        ));
        assertThat(gradeService.computeStudentGpa(1L, null).standing()).isEqualTo("EXCELLENT");

        when(gradeRepository.findByStudentIdStudent(1L)).thenReturn(List.of(
                buildGrade(1L, devopsCourse, 14.5, 20.0, 1.0, ExamType.FINAL, "S1")
        ));
        assertThat(gradeService.computeStudentGpa(1L, null).standing()).isEqualTo("VERY_GOOD");

        when(gradeRepository.findByStudentIdStudent(1L)).thenReturn(List.of(
                buildGrade(1L, devopsCourse, 10.5, 20.0, 1.0, ExamType.FINAL, "S1")
        ));
        assertThat(gradeService.computeStudentGpa(1L, null).standing()).isEqualTo("PASS");

        when(gradeRepository.findByStudentIdStudent(1L)).thenReturn(List.of(
                buildGrade(1L, devopsCourse, 7.0, 20.0, 1.0, ExamType.FINAL, "S1")
        ));
        assertThat(gradeService.computeStudentGpa(1L, null).standing()).isEqualTo("FAIL");
    }
}
