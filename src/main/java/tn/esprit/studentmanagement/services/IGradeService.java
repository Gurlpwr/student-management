package tn.esprit.studentmanagement.services;

import tn.esprit.studentmanagement.dto.GradeRequest;
import tn.esprit.studentmanagement.dto.GradeResponse;
import tn.esprit.studentmanagement.dto.StudentGpaResponse;

import java.util.List;

public interface IGradeService {
    GradeResponse createGrade(GradeRequest request);
    List<GradeResponse> getAllGrades();
    GradeResponse getGradeById(Long id);
    List<GradeResponse> getGradesByStudent(Long studentId);
    List<GradeResponse> getGradesByCourse(Long courseId);
    GradeResponse updateGrade(Long id, GradeRequest request);
    void deleteGrade(Long id);
    StudentGpaResponse computeStudentGpa(Long studentId, String semester);
}
