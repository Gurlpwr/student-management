package tn.esprit.studentmanagement.services;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tn.esprit.studentmanagement.entities.Student;
import tn.esprit.studentmanagement.repositories.StudentRepository;

import java.util.List;

@Service
public class StudentService implements IStudentService {
    private static final Logger logger = LogManager.getLogger(StudentService.class);
    private final StudentRepository studentRepository;

    @Autowired
    public StudentService(StudentRepository studentRepository) {
        this.studentRepository = studentRepository;
    }

    @Override
    public List<Student> getAllStudents() {
        logger.debug("Demande de la liste complète des étudiants");
        List<Student> students = studentRepository.findAll();
        logger.info("{} étudiant(s) récupéré(s)", students.size());
        return students;
    }

    @Override
    public Student getStudentById(Long id) {
        logger.debug("Recherche de l'étudiant avec l'id {}", id);
        if (id == null || id <= 0) {
            logger.warn("Identifiant étudiant invalide: {}", id);
            return null;
        }
        return studentRepository.findById(id).orElseGet(() -> {
            logger.warn("Aucun étudiant trouvé pour l'id {}", id);
            return null;
        });
    }

    @Override
    public Student saveStudent(Student student) {
        logger.debug("Sauvegarde demandée pour l'étudiant: {}", student);
        try {
            Student saved = studentRepository.save(student);
            logger.info("Étudiant sauvegardé avec l'id {}", saved.getIdStudent());
            return saved;
        } catch (RuntimeException exception) {
            logger.error("Erreur lors de la sauvegarde de l'étudiant", exception);
            throw exception;
        }
    }

    @Override
    public void deleteStudent(Long id) {
        logger.debug("Suppression demandée pour l'étudiant avec l'id {}", id);
        if (id == null || id <= 0) {
            logger.warn("Impossible de supprimer: identifiant invalide {}", id);
            return;
        }
        try {
            studentRepository.deleteById(id);
            logger.info("Étudiant avec l'id {} supprimé", id);
        } catch (RuntimeException exception) {
            logger.error("Erreur lors de la suppression de l'étudiant {}", id, exception);
            throw exception;
        }
    }
}
