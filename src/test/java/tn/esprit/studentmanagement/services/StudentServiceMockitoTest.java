package tn.esprit.studentmanagement.services;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.studentmanagement.entities.Student;
import tn.esprit.studentmanagement.repositories.StudentRepository;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentServiceMockitoTest {

    @Mock
    private StudentRepository studentRepository;

    @InjectMocks
    private StudentService studentService;

    @Test
    void getAllStudents_shouldReturnRepositoryList() {
        Student student = new Student();
        student.setIdStudent(1L);
        when(studentRepository.findAll()).thenReturn(List.of(student));

        List<Student> result = studentService.getAllStudents();

        assertEquals(1, result.size());
        verify(studentRepository).findAll();
    }

    @Test
    void getStudentById_shouldReturnStudent() {
        Student student = new Student();
        student.setIdStudent(7L);
        when(studentRepository.findById(7L)).thenReturn(Optional.of(student));

        assertEquals(student, studentService.getStudentById(7L));
    }

    @Test
    void getStudentById_shouldWarnAndReturnNullForInvalidId() {
        assertNull(studentService.getStudentById(-1L));
        verifyNoInteractions(studentRepository);
    }

    @Test
    void saveStudent_shouldCallRepository() {
        Student student = new Student();
        student.setFirstName("Maissa");
        when(studentRepository.save(student)).thenReturn(student);

        assertEquals(student, studentService.saveStudent(student));
        verify(studentRepository).save(student);
    }

    @Test
    void deleteStudent_shouldCallRepository() {
        studentService.deleteStudent(5L);
        verify(studentRepository).deleteById(5L);
    }
}
