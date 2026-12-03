package tn.esprit.studentmanagement.dto;

import tn.esprit.studentmanagement.entities.ExamType;

import java.time.LocalDate;

public record GradeRequest(
        Long studentId,
        Long courseId,
        Double score,
        Double maxScore,
        Double coefficient,
        ExamType examType,
        String semester,
        LocalDate gradedDate,
        String remarks
) {
}
