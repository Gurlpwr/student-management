package tn.esprit.studentmanagement.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.esprit.studentmanagement.entities.Grade;

import java.util.List;

@Repository
public interface GradeRepository extends JpaRepository<Grade, Long> {
    List<Grade> findByStudentIdStudent(Long studentId);
    List<Grade> findByCourseIdCourse(Long courseId);
    List<Grade> findByStudentIdStudentAndCourseIdCourse(Long studentId, Long courseId);
    List<Grade> findByStudentIdStudentAndSemesterIgnoreCase(Long studentId, String semester);
}
