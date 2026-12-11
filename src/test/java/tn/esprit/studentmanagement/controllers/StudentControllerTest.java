package tn.esprit.studentmanagement.controllers;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tn.esprit.studentmanagement.dto.StudentDTO;
import tn.esprit.studentmanagement.entities.Student;
import tn.esprit.studentmanagement.mapper.StudentMapper;
import tn.esprit.studentmanagement.services.IStudentService;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(StudentController.class)
@Import(StudentMapper.class)
class StudentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private IStudentService studentService;

    private Student student() {
        Student student = new Student();
        student.setIdStudent(1L);
        student.setFirstName("Maissa");
        student.setLastName("Guizani");
        student.setEmail("maissa@example.com");
        student.setPhone("12345678");
        student.setDateOfBirth(LocalDate.of(2000, 5, 20));
        student.setAddress("Tunis");
        return student;
    }

    @Test
    void getAllStudents_shouldReturnDtoList() throws Exception {
        when(studentService.getAllStudents()).thenReturn(List.of(student()));

        mockMvc.perform(get("/students/getAllStudents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idStudent").value(1))
                .andExpect(jsonPath("$[0].firstName").value("Maissa"))
                .andExpect(jsonPath("$[0].email").value("maissa@example.com"));
    }

    @Test
    void getStudent_shouldReturnOneDto() throws Exception {
        when(studentService.getStudentById(1L)).thenReturn(student());

        mockMvc.perform(get("/students/getStudent/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Maissa"))
                .andExpect(jsonPath("$.dateOfBirth").value("2000-05-20"));
    }

    @Test
    void createStudent_shouldReturnSavedDto() throws Exception {
        StudentDTO request = new StudentDTO(null, "Maissa", "Guizani", "maissa@example.com",
                "12345678", LocalDate.of(2000, 5, 20), "Tunis", null);

        when(studentService.saveStudent(any(Student.class))).thenReturn(student());

        mockMvc.perform(post("/students/createStudent")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idStudent").value(1))
                .andExpect(jsonPath("$.lastName").value("Guizani"));
    }

    @Test
    void updateStudent_shouldReturnUpdatedDto() throws Exception {
        StudentDTO request = new StudentDTO(1L, "Maissa", "Updated", "maissa@example.com",
                "12345678", LocalDate.of(2000, 5, 20), "Tunis", null);

        Student updated = student();
        updated.setLastName("Updated");

        when(studentService.getStudentById(1L)).thenReturn(student());
        when(studentService.saveStudent(any(Student.class))).thenReturn(updated);

        mockMvc.perform(put("/students/updateStudent")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idStudent").value(1))
                .andExpect(jsonPath("$.lastName").value("Updated"));
    }

    @Test
    void deleteStudent_shouldReturnOk() throws Exception {
        doNothing().when(studentService).deleteStudent(1L);

        mockMvc.perform(delete("/students/deleteStudent/1"))
                .andExpect(status().isOk());
    }
}
