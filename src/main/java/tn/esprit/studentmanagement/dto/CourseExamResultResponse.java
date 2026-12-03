package tn.esprit.studentmanagement.dto;

import java.util.List;

public record CourseExamResultResponse(
        Long courseId,
        String courseCode,
        String courseName,
        int credit,
        double weightedAverageOutOf20,
        double gpaPoints,
        boolean passed,
        List<GradeResponse> exams
) {
}
