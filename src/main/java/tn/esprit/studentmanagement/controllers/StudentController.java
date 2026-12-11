package tn.esprit.studentmanagement.controllers;

import lombok.AllArgsConstructor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.web.bind.annotation.*;
import tn.esprit.studentmanagement.dto.StudentDTO;
import tn.esprit.studentmanagement.entities.Student;
import tn.esprit.studentmanagement.mapper.StudentMapper;
import tn.esprit.studentmanagement.services.IStudentService;

import java.util.List;

/**
 * API REST du module Student.
 * Contrat expose : StudentDTO (jamais l'entite JPA directement).
 * Routes conservees pour compatibilite avec le front existant.
 */
@RestController
@RequestMapping("/students")
@CrossOrigin(origins = "http://localhost:4200")
@AllArgsConstructor
public class StudentController {
    private static final Logger logger = LogManager.getLogger(StudentController.class);
    private final IStudentService studentService;
    private final StudentMapper studentMapper;

    @GetMapping("/getAllStudents")
    public List<StudentDTO> getAllStudents() {
        logger.info("GET /students/getAllStudents");
        return studentService.getAllStudents()
                .stream()
                .map(studentMapper::toDTO)
                .toList();
    }

    @GetMapping("/getStudent/{id}")
    public StudentDTO getStudent(@PathVariable Long id) {
        logger.info("GET /students/getStudent/{}", id);
        Student student = studentService.getStudentById(id);
        if (student == null) {
            logger.warn("Student {} not found", id);
        }
        return studentMapper.toDTO(student);
    }

    @PostMapping("/createStudent")
    public StudentDTO createStudent(@RequestBody StudentDTO studentDTO) {
        logger.info("POST /students/createStudent");
        try {
            Student saved = studentService.saveStudent(studentMapper.toEntity(studentDTO));
            return studentMapper.toDTO(saved);
        } catch (RuntimeException exception) {
            logger.error("Error while creating a student", exception);
            throw exception;
        }
    }

    @PutMapping("/updateStudent")
    public StudentDTO updateStudent(@RequestBody StudentDTO studentDTO) {
        logger.info("PUT /students/updateStudent");
        try {
            Student existing = (studentDTO.idStudent() != null)
                    ? studentService.getStudentById(studentDTO.idStudent())
                    : null;

            if (existing != null) {
                studentMapper.updateEntity(studentDTO, existing);
                return studentMapper.toDTO(studentService.saveStudent(existing));
            }

            // id absent ou introuvable : creation
            Student saved = studentService.saveStudent(studentMapper.toEntity(studentDTO));
            return studentMapper.toDTO(saved);
        } catch (RuntimeException exception) {
            logger.error("Error while updating a student", exception);
            throw exception;
        }
    }

    @DeleteMapping("/deleteStudent/{id}")
    public void deleteStudent(@PathVariable Long id) {
        logger.info("DELETE /students/deleteStudent/{}", id);
        try {
            studentService.deleteStudent(id);
        } catch (RuntimeException exception) {
            logger.error("Error while deleting student {}", id, exception);
            throw exception;
        }
    }
}
