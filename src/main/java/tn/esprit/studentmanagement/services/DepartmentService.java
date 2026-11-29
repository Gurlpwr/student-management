package tn.esprit.studentmanagement.services;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.stereotype.Service;
import tn.esprit.studentmanagement.entities.Department;
import tn.esprit.studentmanagement.repositories.DepartmentRepository;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class DepartmentService implements IDepartmentService {
    private static final Logger logger = LogManager.getLogger(DepartmentService.class);

    private final DepartmentRepository departmentRepository;

    public DepartmentService(DepartmentRepository departmentRepository) {
        this.departmentRepository = departmentRepository;
    }

    @Override
    public List<Department> getAllDepartments() {
        logger.debug("Retrieving all departments");
        List<Department> departments = departmentRepository.findAll();
        logger.info("Retrieved {} departments", departments.size());
        return departments;
    }

    @Override
    public Department getDepartmentById(Long idDepartment) {
        logger.debug("Retrieving department with id {}", idDepartment);
        return departmentRepository.findById(idDepartment)
                .orElseThrow(() -> {
                    logger.error("Department with id {} was not found", idDepartment);
                    return new NoSuchElementException("Department not found with id " + idDepartment);
                });
    }

    @Override
    public Department saveDepartment(Department department) {
        logger.debug("Saving department {}", department.getName());
        Department savedDepartment = departmentRepository.save(department);
        logger.info("Saved department with id {}", savedDepartment.getIdDepartment());
        return savedDepartment;
    }

    @Override
    public void deleteDepartment(Long idDepartment) {
        logger.debug("Deleting department with id {}", idDepartment);
        departmentRepository.deleteById(idDepartment);
        logger.info("Deleted department with id {}", idDepartment);
    }
}
