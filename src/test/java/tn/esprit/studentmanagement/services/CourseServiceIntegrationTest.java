package tn.esprit.studentmanagement.services;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.studentmanagement.config.MySqlTestConfiguration;
import tn.esprit.studentmanagement.dto.CourseRequest;
import tn.esprit.studentmanagement.dto.CourseResponse;
import tn.esprit.studentmanagement.entities.Course;
import tn.esprit.studentmanagement.entities.Enrollment;
import tn.esprit.studentmanagement.entities.Status;
import tn.esprit.studentmanagement.exceptions.CourseHasEnrollmentsException;
import tn.esprit.studentmanagement.exceptions.CourseNotFoundException;
import tn.esprit.studentmanagement.exceptions.DuplicateCourseException;
import tn.esprit.studentmanagement.repositories.CourseRepository;
import tn.esprit.studentmanagement.repositories.EnrollmentRepository;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(MySqlTestConfiguration.class)
@Transactional
class CourseServiceIntegrationTest {
    @Autowired private ICourseService service;
    @Autowired private CourseRepository courseRepository;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private EntityManager entityManager;

    private CourseRequest request(String code) {
        return new CourseRequest("DevOps", code, 4, "CI/CD");
    }

    @Test
    void createPersistsAndSearchesCaseInsensitively() {
        CourseResponse created = service.createCourse(request("IT101"));
        entityManager.clear();
        assertThat(created.idCourse()).isNotNull();
        assertThat(service.getCourseById(created.idCourse())).isEqualTo(created);
        assertThat(service.getCourseByCode("it101")).isEqualTo(created);
        assertThat(service.getAllCourses()).contains(created);
    }

    @Test
    void duplicateCodeIsRejectedEvenWithDifferentCase() {
        service.createCourse(request("IT102"));
        assertThatThrownBy(() -> service.createCourse(request("it102")))
                .isInstanceOf(DuplicateCourseException.class);
    }

    @Test
    void updatePersistsChanges() {
        CourseResponse created = service.createCourse(request("IT103"));
        CourseResponse updated = service.updateCourse(created.idCourse(),
                new CourseRequest("Advanced DevOps", "IT103B", 5, null));
        entityManager.clear();
        assertThat(service.getCourseById(created.idCourse())).isEqualTo(updated);
        assertThat(updated.credit()).isEqualTo(5);
        assertThat(courseRepository.findByCodeIgnoreCase("IT103")).isEmpty();
    }

    @Test
    void updateCannotStealAnotherCourseCode() {
        CourseResponse first = service.createCourse(request("IT104A"));
        service.createCourse(request("IT104B"));
        assertThatThrownBy(() -> service.updateCourse(first.idCourse(), request("it104b")))
                .isInstanceOf(DuplicateCourseException.class);
    }

    @Test
    void deleteWithoutEnrollmentsRemovesDatabaseRow() {
        CourseResponse created = service.createCourse(request("IT105"));
        service.deleteCourse(created.idCourse());
        entityManager.clear();
        assertThat(courseRepository.findById(created.idCourse())).isEmpty();
        assertThatThrownBy(() -> service.getCourseById(created.idCourse()))
                .isInstanceOf(CourseNotFoundException.class);
    }

    @Test
    void deleteWithRealEnrollmentIsRejected() {
        CourseResponse created = service.createCourse(request("IT106"));
        Course course = courseRepository.findById(created.idCourse()).orElseThrow();
        Enrollment enrollment = new Enrollment();
        enrollment.setCourse(course);
        enrollment.setEnrollmentDate(LocalDate.of(2026, 1, 1));
        enrollment.setStatus(Status.ACTIVE);
        // The current Enrollment mapping allows a nullable Student association.
        Enrollment saved = enrollmentRepository.saveAndFlush(enrollment);
        entityManager.clear();
        assertThat(courseRepository.countEnrollments(created.idCourse())).isEqualTo(1);
        assertThatThrownBy(() -> service.deleteCourse(created.idCourse()))
                .isInstanceOf(CourseHasEnrollmentsException.class);
        // The test transaction is rolled back after this test, including the fixture.
        assertThat(saved.getIdEnrollment()).isNotNull();
    }

    @Test
    void databaseUniqueConstraintRejectsDirectDuplicateInsert() {
        service.createCourse(request("IT107"));
        Course duplicate = new Course();
        duplicate.setCode("IT107");
        duplicate.setName("Duplicate");
        duplicate.setCredit(4);
        assertThatThrownBy(() -> courseRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
