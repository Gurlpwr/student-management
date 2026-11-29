package tn.esprit.studentmanagement.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.studentmanagement.dto.CourseRequest;
import tn.esprit.studentmanagement.dto.CourseResponse;
import tn.esprit.studentmanagement.entities.Course;
import tn.esprit.studentmanagement.exceptions.CourseHasEnrollmentsException;
import tn.esprit.studentmanagement.exceptions.CourseNotFoundException;
import tn.esprit.studentmanagement.exceptions.DuplicateCourseException;
import tn.esprit.studentmanagement.mappers.CourseMapper;
import tn.esprit.studentmanagement.repositories.CourseRepository;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class CourseService implements ICourseService {
    private final CourseRepository courseRepository;
    private final CourseMapper courseMapper;

    public CourseService(CourseRepository courseRepository, CourseMapper courseMapper) {
        this.courseRepository = courseRepository;
        this.courseMapper = courseMapper;
    }

    @Override
    @Transactional
    public CourseResponse createCourse(CourseRequest request) {
        String code = normalizeCode(request.code());
        if (courseRepository.existsByCodeIgnoreCase(code)) {
            throw new DuplicateCourseException(code);
        }
        Course course = new Course();
        courseMapper.updateEntity(course, request, code);
        return courseMapper.toResponse(courseRepository.saveAndFlush(course));
    }

    @Override
    public List<CourseResponse> getAllCourses() {
        return courseRepository.findAll().stream().map(courseMapper::toResponse).toList();
    }

    @Override
    public CourseResponse getCourseById(Long id) {
        return courseMapper.toResponse(findCourse(id));
    }

    @Override
    public CourseResponse getCourseByCode(String code) {
        String normalizedCode = normalizeCode(code);
        return courseRepository.findByCodeIgnoreCase(normalizedCode)
                .map(courseMapper::toResponse)
                .orElseThrow(() -> new CourseNotFoundException("Course not found for code: " + normalizedCode));
    }

    @Override
    @Transactional
    public CourseResponse updateCourse(Long id, CourseRequest request) {
        Course course = findCourse(id);
        String code = normalizeCode(request.code());
        if (courseRepository.existsByCodeIgnoreCaseAndIdCourseNot(code, id)) {
            throw new DuplicateCourseException(code);
        }
        courseMapper.updateEntity(course, request, code);
        return courseMapper.toResponse(courseRepository.saveAndFlush(course));
    }

    @Override
    @Transactional
    public void deleteCourse(Long id) {
        Course course = findCourse(id);
        if (courseRepository.countEnrollments(id) > 0) {
            throw new CourseHasEnrollmentsException(id);
        }
        courseRepository.delete(course);
        courseRepository.flush();
    }

    private Course findCourse(Long id) {
        return courseRepository.findById(id)
                .orElseThrow(() -> new CourseNotFoundException("Course not found for id: " + id));
    }

    private String normalizeCode(String code) {
        return code.strip();
    }
}
