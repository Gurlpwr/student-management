package tn.esprit.studentmanagement.services;

import tn.esprit.studentmanagement.dto.CourseRequest;
import tn.esprit.studentmanagement.dto.CourseResponse;

import java.util.List;

public interface ICourseService {
    CourseResponse createCourse(CourseRequest request);
    List<CourseResponse> getAllCourses();
    CourseResponse getCourseById(Long id);
    CourseResponse getCourseByCode(String code);
    CourseResponse updateCourse(Long id, CourseRequest request);
    void deleteCourse(Long id);
}
