package tn.esprit.studentmanagement.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
    private static final Logger LOGGER = LoggerFactory.getLogger(CourseService.class);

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
            LOGGER.warn("Course operation rejected: duplicate code");
            throw new DuplicateCourseException(code);
        }
        Course course = new Course();
        courseMapper.updateEntity(course, request, code);
        Course saved = courseRepository.saveAndFlush(course);
        LOGGER.info("Course created: id={}", saved.getIdCourse());
        return courseMapper.toResponse(saved);
    }

    @Override
    public List<CourseResponse> getAllCourses() {
        LOGGER.debug("Listing courses");
        return courseRepository.findAll().stream().map(courseMapper::toResponse).toList();
    }

    @Override
    public CourseResponse getCourseById(Long id) {
        LOGGER.debug("Retrieving course: id={}", id);
        return courseMapper.toResponse(findCourse(id));
    }

    @Override
    public CourseResponse getCourseByCode(String code) {
        LOGGER.debug("Searching course by code");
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
            LOGGER.warn("Course update rejected: duplicate code, id={}", id);
            throw new DuplicateCourseException(code);
        }
        courseMapper.updateEntity(course, request, code);
        Course saved = courseRepository.saveAndFlush(course);
        LOGGER.info("Course updated: id={}", saved.getIdCourse());
        return courseMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void deleteCourse(Long id) {
        Course course = findCourse(id);
        if (courseRepository.countEnrollments(id) > 0) {
            LOGGER.warn("Course deletion rejected: existing enrollments, id={}", id);
            throw new CourseHasEnrollmentsException(id);
        }
        courseRepository.delete(course);
        courseRepository.flush();
        LOGGER.info("Course deleted: id={}", id);
    }

    private Course findCourse(Long id) {
        return courseRepository.findById(id)
                .orElseThrow(() -> new CourseNotFoundException("Course not found for id: " + id));
    }

    private String normalizeCode(String code) {
        return code.strip();
    }
}
