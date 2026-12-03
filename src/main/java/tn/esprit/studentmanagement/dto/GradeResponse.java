package tn.esprit.studentmanagement.dto;

import tn.esprit.studentmanagement.entities.ExamType;

import java.time.LocalDate;

public record GradeResponse(
        Long idGrade,
        Long studentId,
        String studentName,
        Long courseId,
        String courseCode,
        String courseName,
        int courseCredit,
        Double score,
        Double maxScore,
        Double normalizedScoreOutOf20,
        Double coefficient,
        ExamType examType,
        String semester,
        LocalDate gradedDate,
        String remarks
) {
}
