package tn.esprit.studentmanagement.controllers;

import lombok.AllArgsConstructor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.web.bind.annotation.*;
import tn.esprit.studentmanagement.entities.Student;
import tn.esprit.studentmanagement.services.IStudentService;

import java.util.List;

@RestController
@RequestMapping("/students")
@CrossOrigin(origins = "http://localhost:4200")
@AllArgsConstructor
public class StudentController {
    private static final Logger logger = LogManager.getLogger(StudentController.class);
    private final IStudentService studentService;

    @GetMapping("/getAllStudents")
    public List<Student> getAllStudents() {
        logger.info("GET /students/getAllStudents");
        logger.debug("Récupération de tous les étudiants");
        return studentService.getAllStudents();
    }

    @GetMapping("/getStudent/{id}")
    public Student getStudent(@PathVariable Long id) {
        logger.info("GET /students/getStudent/{}", id);
        Student student = studentService.getStudentById(id);
        if (student == null) {
            logger.warn("Étudiant {} introuvable", id);
        }
        return student;
    }

    @PostMapping("/createStudent")
    public Student createStudent(@RequestBody Student student) {
        logger.info("POST /students/createStudent");
        logger.debug("Création demandée pour l'étudiant {}", student);
        try {
            return studentService.saveStudent(student);
        } catch (RuntimeException exception) {
            logger.error("Erreur pendant la création d'un étudiant", exception);
            throw exception;
        }
    }

    @PutMapping("/updateStudent")
    public Student updateStudent(@RequestBody Student student) {
        logger.info("PUT /students/updateStudent");
        logger.debug("Mise à jour demandée pour l'étudiant {}", student);
        try {
            return studentService.saveStudent(student);
        } catch (RuntimeException exception) {
            logger.error("Erreur pendant la mise à jour d'un étudiant", exception);
            throw exception;
        }
    }

    @DeleteMapping("/deleteStudent/{id}")
    public void deleteStudent(@PathVariable Long id) {
        logger.info("DELETE /students/deleteStudent/{}", id);
        try {
            studentService.deleteStudent(id);
        } catch (RuntimeException exception) {
            logger.error("Erreur pendant la suppression de l'étudiant {}", id, exception);
            throw exception;
        }
    }
}
