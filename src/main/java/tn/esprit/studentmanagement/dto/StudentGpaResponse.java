package tn.esprit.studentmanagement.dto;

import java.util.List;

public record StudentGpaResponse(
        Long studentId,
        String studentName,
        String semester,
        int totalCoursesEvaluated,
        int totalCreditsAttempted,
        int totalCreditsEarned,
        double overallAverageOutOf20,
        double gpa,
        String standing,
        List<CourseExamResultResponse> courseResults
) {
}
