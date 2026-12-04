package tn.esprit.studentmanagement.dto;

public record CourseResponse(Long idCourse, String name, String code,
                             int credit, String description) {}
