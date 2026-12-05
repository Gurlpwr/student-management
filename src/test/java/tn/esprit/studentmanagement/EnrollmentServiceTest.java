package tn.esprit.studentmanagement;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.studentmanagement.entities.Enrollment;
import tn.esprit.studentmanagement.repositories.EnrollmentRepository;
import tn.esprit.studentmanagement.services.EnrollmentService;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnrollmentServiceTest {

    @Mock
    private EnrollmentRepository repository;

    @InjectMocks
    private EnrollmentService service;

    @Test
    void returnsAllEnrollments() {
        List<Enrollment> expected = List.of(new Enrollment());
        when(repository.findAll()).thenReturn(expected);

        assertEquals(expected, service.getAllEnrollments());
        verify(repository).findAll();
    }

    @Test
    void returnsEnrollmentById() {
        Enrollment expected = new Enrollment();
        when(repository.findById(1L)).thenReturn(Optional.of(expected));

        assertSame(expected, service.getEnrollmentById(1L));
        verify(repository).findById(1L);
    }

    @Test
    void savesEnrollment() {
        Enrollment enrollment = new Enrollment();
        when(repository.save(enrollment)).thenReturn(enrollment);

        assertSame(enrollment, service.saveEnrollment(enrollment));
        verify(repository).save(enrollment);
    }

    @Test
    void deletesEnrollmentById() {
        service.deleteEnrollment(1L);

        verify(repository).deleteById(1L);
    }
}