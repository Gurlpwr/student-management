package tn.esprit.studentmanagement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CourseRequest(
        @NotBlank(message = "Course name is required")
        @Size(max = 255, message = "Course name must not exceed 255 characters")
        String name,
        @NotBlank(message = "Course code is required")
        @Size(max = 255, message = "Course code must not exceed 255 characters")
        String code,
        @NotNull(message = "Credits are required")
        @Positive(message = "Credits must be positive")
        Integer credit,
        @Size(max = 255, message = "Description must not exceed 255 characters")
        String description
) {}
