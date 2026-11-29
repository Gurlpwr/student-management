package tn.esprit.studentmanagement;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.studentmanagement.entities.Department;
import tn.esprit.studentmanagement.repositories.DepartmentRepository;
import tn.esprit.studentmanagement.services.DepartmentService;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:department-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
@Transactional
class DepartmentServiceIntegrationTest {

    @Autowired
    private DepartmentService departmentService;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Test
    void getAllDepartmentsReturnsPersistedDepartments() {
        Department department = departmentService.saveDepartment(createDepartment("Computer Science"));

        List<Department> departments = departmentService.getAllDepartments();

        assertTrue(departments.stream().anyMatch(found -> found.getIdDepartment().equals(department.getIdDepartment())));
    }

    @Test
    void getDepartmentByIdReturnsPersistedDepartment() {
        Department savedDepartment = departmentService.saveDepartment(createDepartment("Mathematics"));

        Department foundDepartment = departmentService.getDepartmentById(savedDepartment.getIdDepartment());

        assertEquals("Mathematics", foundDepartment.getName());
    }

    @Test
    void saveDepartmentPersistsDepartment() {
        Department savedDepartment = departmentService.saveDepartment(createDepartment("Physics"));

        assertNotNull(savedDepartment.getIdDepartment());
        assertTrue(departmentRepository.existsById(savedDepartment.getIdDepartment()));
    }

    @Test
    void deleteDepartmentRemovesPersistedDepartment() {
        Department savedDepartment = departmentService.saveDepartment(createDepartment("Chemistry"));

        departmentService.deleteDepartment(savedDepartment.getIdDepartment());

        assertFalse(departmentRepository.existsById(savedDepartment.getIdDepartment()));
    }

    private Department createDepartment(String name) {
        Department department = new Department();
        department.setName(name);
        department.setLocation("Main Campus");
        department.setPhone("12345678");
        department.setHead("Department Head");
        return department;
    }
}
