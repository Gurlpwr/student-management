package tn.esprit.studentmanagement;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.studentmanagement.entities.Enrollment;
import tn.esprit.studentmanagement.repositories.EnrollmentRepository;
import tn.esprit.studentmanagement.services.EnrollmentService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
@Transactional
class EnrollmentServiceIntegrationTest {

    @Autowired
    private EnrollmentService service;

    @Autowired
    private EnrollmentRepository repository;

    @Test
    void savesEnrollmentInDatabase() {
        Enrollment saved = service.saveEnrollment(new Enrollment());

        assertNotNull(saved.getIdEnrollment());
    }

    @Test
    void getsSavedEnrollmentById() {
        Enrollment saved = service.saveEnrollment(new Enrollment());

        Enrollment found = service.getEnrollmentById(saved.getIdEnrollment());

        assertEquals(saved.getIdEnrollment(), found.getIdEnrollment());
    }

    @Test
    void deletesEnrollmentFromDatabase() {
        Enrollment saved = service.saveEnrollment(new Enrollment());
        Long id = saved.getIdEnrollment();

        service.deleteEnrollment(id);

        assertFalse(repository.existsById(id));
    }
}