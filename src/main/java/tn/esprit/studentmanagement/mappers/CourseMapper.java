package tn.esprit.studentmanagement.mappers;

import org.springframework.stereotype.Component;
import tn.esprit.studentmanagement.dto.CourseRequest;
import tn.esprit.studentmanagement.dto.CourseResponse;
import tn.esprit.studentmanagement.entities.Course;

@Component
public class CourseMapper {
    public CourseResponse toResponse(Course course) {
        return new CourseResponse(course.getIdCourse(), course.getName(),
                course.getCode(), course.getCredit(), course.getDescription());
    }

    public void updateEntity(Course course, CourseRequest request, String normalizedCode) {
        course.setName(request.name().strip());
        course.setCode(normalizedCode);
        course.setCredit(request.credit());
        course.setDescription(request.description() == null ? null : request.description().strip());
    }
}
