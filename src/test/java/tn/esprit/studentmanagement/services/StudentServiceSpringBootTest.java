package tn.esprit.studentmanagement.services;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.studentmanagement.entities.Student;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class StudentServiceSpringBootTest {

    @Autowired
    private IStudentService studentService;

    @Test
    void getAllStudents_shouldReturnAListWithoutMockito() {
        assertNotNull(studentService.getAllStudents());
    }

    @Test
    void saveAndFindStudent_shouldUseRealRepository() {
        Student student = new Student();
        student.setFirstName("Test");
        student.setLastName("SpringBoot");
        student.setEmail("test.springboot@example.com");

        Student saved = studentService.saveStudent(student);

        assertNotNull(saved.getIdStudent());
        assertEquals(saved.getEmail(), studentService.getStudentById(saved.getIdStudent()).getEmail());
    }

    @Test
    void deleteStudent_shouldUseRealRepository() {
        Student student = new Student();
        student.setFirstName("Delete");
        student.setLastName("Test");
        Student saved = studentService.saveStudent(student);

        studentService.deleteStudent(saved.getIdStudent());

        assertNull(studentService.getStudentById(saved.getIdStudent()));
    }
}
