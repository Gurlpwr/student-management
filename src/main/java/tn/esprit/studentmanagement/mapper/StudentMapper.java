package tn.esprit.studentmanagement.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.studentmanagement.dto.StudentDTO;
import tn.esprit.studentmanagement.entities.Department;
import tn.esprit.studentmanagement.entities.Student;

/**
 * Conversion Entity <-> DTO pour le module Student.
 */
@Component
public class StudentMapper {

    public StudentDTO toDTO(Student student) {
        if (student == null) {
            return null;
        }
        Long departmentId = (student.getDepartment() != null)
                ? student.getDepartment().getIdDepartment()
                : null;
        return new StudentDTO(
                student.getIdStudent(),
                student.getFirstName(),
                student.getLastName(),
                student.getEmail(),
                student.getPhone(),
                student.getDateOfBirth(),
                student.getAddress(),
                departmentId
        );
    }

    /**
     * Conversion DTO -> nouvelle entite (creation).
     * L'id est genere par la base (IDENTITY).
     */
    public Student toEntity(StudentDTO dto) {
        if (dto == null) {
            return null;
        }
        Student student = new Student();
        applyFields(dto, student);
        return student;
    }

    /**
     * Met a jour une entite existante a partir du DTO (update sans toucher a l'id).
     */
    public void updateEntity(StudentDTO dto, Student student) {
        if (dto == null || student == null) {
            return;
        }
        applyFields(dto, student);
    }

    private void applyFields(StudentDTO dto, Student student) {
        student.setFirstName(dto.firstName());
        student.setLastName(dto.lastName());
        student.setEmail(dto.email());
        student.setPhone(dto.phone());
        student.setDateOfBirth(dto.dateOfBirth());
        student.setAddress(dto.address());

        if (dto.departmentId() != null) {
            Department department = new Department();
            department.setIdDepartment(dto.departmentId());
            student.setDepartment(department);
        } else {
            student.setDepartment(null);
        }
    }
}
