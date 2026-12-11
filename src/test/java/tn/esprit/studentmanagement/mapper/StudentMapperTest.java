package tn.esprit.studentmanagement.mapper;

import org.junit.jupiter.api.Test;
import tn.esprit.studentmanagement.dto.StudentDTO;
import tn.esprit.studentmanagement.entities.Department;
import tn.esprit.studentmanagement.entities.Student;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class StudentMapperTest {

    private final StudentMapper mapper = new StudentMapper();

    @Test
    void toDTO_shouldMapAllFieldsIncludingDepartmentId() {
        Department department = new Department();
        department.setIdDepartment(3L);

        Student student = new Student();
        student.setIdStudent(1L);
        student.setFirstName("Maissa");
        student.setLastName("Guizani");
        student.setEmail("maissa@example.com");
        student.setPhone("12345678");
        student.setDateOfBirth(LocalDate.of(2000, 5, 20));
        student.setAddress("Tunis");
        student.setDepartment(department);

        StudentDTO dto = mapper.toDTO(student);

        assertNotNull(dto);
        assertEquals(1L, dto.idStudent());
        assertEquals("Maissa", dto.firstName());
        assertEquals("Guizani", dto.lastName());
        assertEquals("maissa@example.com", dto.email());
        assertEquals("12345678", dto.phone());
        assertEquals(LocalDate.of(2000, 5, 20), dto.dateOfBirth());
        assertEquals("Tunis", dto.address());
        assertEquals(3L, dto.departmentId());
    }

    @Test
    void toDTO_shouldReturnNull_whenEntityIsNull() {
        assertNull(mapper.toDTO(null));
    }

    @Test
    void toEntity_shouldMapFieldsAndDepartmentStub() {
        StudentDTO dto = new StudentDTO(null, "Ali", "Ben", "ali@example.com",
                "999", LocalDate.of(1999, 1, 1), "Sfax", 8L);

        Student student = mapper.toEntity(dto);

        assertNotNull(student);
        assertNull(student.getIdStudent());
        assertEquals("Ali", student.getFirstName());
        assertEquals("Ben", student.getLastName());
        assertEquals("ali@example.com", student.getEmail());
        assertEquals("999", student.getPhone());
        assertEquals(LocalDate.of(1999, 1, 1), student.getDateOfBirth());
        assertEquals("Sfax", student.getAddress());
        assertNotNull(student.getDepartment());
        assertEquals(8L, student.getDepartment().getIdDepartment());
    }

    @Test
    void toEntity_shouldReturnNull_whenDtoIsNull() {
        assertNull(mapper.toEntity(null));
    }

    @Test
    void updateEntity_shouldUpdateExistingStudent() {
        Student existing = new Student();
        existing.setIdStudent(5L);
        existing.setFirstName("Old");
        existing.setEmail("old@example.com");

        StudentDTO dto = new StudentDTO(5L, "New", "Name", "new@example.com",
                "111", LocalDate.of(2001, 2, 3), "Sousse", null);

        mapper.updateEntity(dto, existing);

        assertEquals(5L, existing.getIdStudent());
        assertEquals("New", existing.getFirstName());
        assertEquals("Name", existing.getLastName());
        assertEquals("new@example.com", existing.getEmail());
        assertEquals("111", existing.getPhone());
        assertEquals(LocalDate.of(2001, 2, 3), existing.getDateOfBirth());
        assertEquals("Sousse", existing.getAddress());
        assertNull(existing.getDepartment());
    }
}
