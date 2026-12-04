package tn.esprit.studentmanagement.services;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.studentmanagement.dto.CourseExamResultResponse;
import tn.esprit.studentmanagement.dto.GradeRequest;
import tn.esprit.studentmanagement.dto.GradeResponse;
import tn.esprit.studentmanagement.dto.StudentGpaResponse;
import tn.esprit.studentmanagement.entities.Course;
import tn.esprit.studentmanagement.entities.ExamType;
import tn.esprit.studentmanagement.entities.Grade;
import tn.esprit.studentmanagement.entities.Student;
import tn.esprit.studentmanagement.exceptions.GradeNotFoundException;
import tn.esprit.studentmanagement.exceptions.InvalidGradeException;
import tn.esprit.studentmanagement.mappers.GradeMapper;
import tn.esprit.studentmanagement.repositories.CourseRepository;
import tn.esprit.studentmanagement.repositories.GradeRepository;
import tn.esprit.studentmanagement.repositories.StudentRepository;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class GradeService implements IGradeService {

    private static final Logger logger = LogManager.getLogger(GradeService.class);

    private static final double DEFAULT_MAX_SCORE = 20.0;
    private static final double DEFAULT_COEFFICIENT = 1.0;
    private static final double PASSING_SCORE_OUT_OF_20 = 10.0;

    private final GradeRepository gradeRepository;
    private final StudentRepository studentRepository;
    private final CourseRepository courseRepository;
    private final GradeMapper gradeMapper;

    public GradeService(
            GradeRepository gradeRepository,
            StudentRepository studentRepository,
            CourseRepository courseRepository,
            GradeMapper gradeMapper
    ) {
        this.gradeRepository = gradeRepository;
        this.studentRepository = studentRepository;
        this.courseRepository = courseRepository;
        this.gradeMapper = gradeMapper;
    }

    @Override
    @Transactional
    public GradeResponse createGrade(GradeRequest request) {
        logger.info("Creating grade for studentId={} courseId={}",
                request != null ? request.studentId() : null, request != null ? request.courseId() : null);
        Grade grade = new Grade();
        applyRequest(grade, request);
        Grade saved = gradeRepository.save(grade);
        logger.info("Grade created with id={}", saved.getIdGrade());
        return gradeMapper.toResponse(saved);
    }

    @Override
    public List<GradeResponse> getAllGrades() {
        logger.debug("Fetching all grades");
        return gradeRepository.findAll().stream()
                .map(gradeMapper::toResponse)
                .toList();
    }

    @Override
    public GradeResponse getGradeById(Long id) {
        logger.debug("Fetching grade id={}", id);
        return gradeMapper.toResponse(findGrade(id));
    }

    @Override
    public List<GradeResponse> getGradesByStudent(Long studentId) {
        logger.debug("Fetching grades of studentId={}", studentId);
        findStudent(studentId);
        return gradeRepository.findByStudentIdStudent(studentId).stream()
                .map(gradeMapper::toResponse)
                .toList();
    }

    @Override
    public List<GradeResponse> getGradesByCourse(Long courseId) {
        logger.debug("Fetching grades of courseId={}", courseId);
        findCourse(courseId);
        return gradeRepository.findByCourseIdCourse(courseId).stream()
                .map(gradeMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public GradeResponse updateGrade(Long id, GradeRequest request) {
        logger.info("Updating grade id={}", id);
        Grade grade = findGrade(id);
        applyRequest(grade, request);
        Grade saved = gradeRepository.save(grade);
        logger.info("Grade id={} updated", id);
        return gradeMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void deleteGrade(Long id) {
        logger.info("Deleting grade id={}", id);
        Grade grade = findGrade(id);
        gradeRepository.delete(grade);
        logger.info("Grade id={} deleted", id);
    }

    @Override
    public StudentGpaResponse computeStudentGpa(Long studentId, String semester) {
        logger.info("Computing GPA for studentId={} semester={}", studentId, semester);
        Student student = findStudent(studentId);
        String trimmedSemester = semester != null && !semester.isBlank() ? semester.strip() : null;

        List<Grade> grades = trimmedSemester != null
                ? gradeRepository.findByStudentIdStudentAndSemesterIgnoreCase(studentId, trimmedSemester)
                : gradeRepository.findByStudentIdStudent(studentId);

        if (grades.isEmpty()) {
            logger.warn("No grades found for studentId={}", studentId);
            return emptyGpaResponse(student, trimmedSemester);
        }

        Map<Long, List<Grade>> byCourse = grades.stream()
                .collect(Collectors.groupingBy(
                        g -> g.getCourse().getIdCourse(),
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        List<CourseExamResultResponse> courseResults = byCourse.values().stream()
                .map(this::buildCourseResult)
                .toList();

        int totalCreditsAttempted = 0;
        int totalCreditsEarned = 0;
        double weightedScoreSum = 0.0;
        double weightedGpaSum = 0.0;
        int totalWeight = 0;

        for (CourseExamResultResponse courseResult : courseResults) {
            int credit = courseResult.credit();
            int weight = credit > 0 ? credit : 1;
            totalCreditsAttempted += credit;
            if (courseResult.passed()) {
                totalCreditsEarned += credit;
            }
            weightedScoreSum += courseResult.weightedAverageOutOf20() * weight;
            weightedGpaSum += courseResult.gpaPoints() * weight;
            totalWeight += weight;
        }

        if (totalWeight <= 0) {
            return emptyGpaResponse(student, trimmedSemester);
        }

        double overallAverage = gradeMapper.roundTwoDecimals(weightedScoreSum / totalWeight);
        double gpa = gradeMapper.roundTwoDecimals(weightedGpaSum / totalWeight);
        logger.info("GPA computed for studentId={}: average={}/20, gpa={}", studentId, overallAverage, gpa);

        return new StudentGpaResponse(
                student.getIdStudent(),
                gradeMapper.buildStudentName(student),
                trimmedSemester != null ? trimmedSemester : "ALL",
                courseResults.size(),
                totalCreditsAttempted,
                totalCreditsEarned,
                overallAverage,
                gpa,
                resolveStanding(overallAverage),
                courseResults
        );
    }

    private StudentGpaResponse emptyGpaResponse(Student student, String semester) {
        return new StudentGpaResponse(
                student.getIdStudent(),
                gradeMapper.buildStudentName(student),
                semester != null ? semester : "ALL",
                0,
                0,
                0,
                0.0,
                0.0,
                "NO_GRADES",
                List.of()
        );
    }

    private CourseExamResultResponse buildCourseResult(List<Grade> courseGrades) {
        Course course = courseGrades.get(0).getCourse();
        double weightedSum = 0.0;
        double totalCoefficient = 0.0;

        for (Grade g : courseGrades) {
            double maxScore = g.getMaxScore() != null && g.getMaxScore() > 0 ? g.getMaxScore() : DEFAULT_MAX_SCORE;
            double coefficient = g.getCoefficient() != null && g.getCoefficient() > 0 ? g.getCoefficient() : DEFAULT_COEFFICIENT;
            double normalized = (g.getScore() / maxScore) * DEFAULT_MAX_SCORE;
            weightedSum += normalized * coefficient;
            totalCoefficient += coefficient;
        }

        double courseAverage = gradeMapper.roundTwoDecimals(weightedSum / totalCoefficient);
        double gpaPoints = toGpaPoints(courseAverage);
        boolean passed = courseAverage >= PASSING_SCORE_OUT_OF_20;
        List<GradeResponse> exams = courseGrades.stream()
                .map(gradeMapper::toResponse)
                .toList();

        return new CourseExamResultResponse(
                course.getIdCourse(),
                course.getCode(),
                course.getName(),
                course.getCredit(),
                courseAverage,
                gpaPoints,
                passed,
                exams
        );
    }

    private void applyRequest(Grade grade, GradeRequest request) {
        if (request == null) {
            throw invalid("Grade request must not be null");
        }
        if (request.studentId() == null) {
            throw invalid("studentId is required");
        }
        if (request.courseId() == null) {
            throw invalid("courseId is required");
        }

        double maxScore = request.maxScore() != null ? request.maxScore() : DEFAULT_MAX_SCORE;
        if (maxScore <= 0) {
            throw invalid("maxScore must be greater than 0");
        }
        if (request.score() == null || request.score() < 0 || request.score() > maxScore) {
            throw invalid("score must be between 0 and " + maxScore);
        }

        double coefficient = request.coefficient() != null ? request.coefficient() : DEFAULT_COEFFICIENT;
        if (coefficient <= 0) {
            throw invalid("coefficient must be greater than 0");
        }

        Student student = findStudent(request.studentId());
        Course course = findCourse(request.courseId());

        grade.setStudent(student);
        grade.setCourse(course);
        grade.setScore(request.score());
        grade.setMaxScore(maxScore);
        grade.setCoefficient(coefficient);
        grade.setExamType(request.examType() != null ? request.examType() : ExamType.FINAL);
        grade.setSemester(request.semester() != null && !request.semester().isBlank() ? request.semester().strip() : "S1");
        grade.setGradedDate(request.gradedDate() != null ? request.gradedDate() : LocalDate.now());
        grade.setRemarks(request.remarks() != null ? request.remarks().strip() : null);
    }

    private InvalidGradeException invalid(String message) {
        logger.error("Invalid grade request: {}", message);
        return new InvalidGradeException(message);
    }

    private Grade findGrade(Long id) {
        return gradeRepository.findById(id)
                .orElseThrow(() -> {
                    logger.error("Grade not found for id={}", id);
                    return new GradeNotFoundException("Grade not found for id: " + id);
                });
    }

    private Student findStudent(Long studentId) {
        return studentRepository.findById(studentId)
                .orElseThrow(() -> {
                    logger.error("Student not found for id={}", studentId);
                    return new GradeNotFoundException("Student not found for id: " + studentId);
                });
    }

    private Course findCourse(Long courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> {
                    logger.error("Course not found for id={}", courseId);
                    return new GradeNotFoundException("Course not found for id: " + courseId);
                });
    }

    private double toGpaPoints(double scoreOutOf20) {
        if (scoreOutOf20 >= 16.0) return 4.0;
        if (scoreOutOf20 >= 14.0) return 3.5;
        if (scoreOutOf20 >= 12.0) return 3.0;
        if (scoreOutOf20 >= 10.0) return 2.0;
        return 0.0;
    }

    private String resolveStanding(double averageOutOf20) {
        if (averageOutOf20 >= 16.0) return "EXCELLENT";
        if (averageOutOf20 >= 14.0) return "VERY_GOOD";
        if (averageOutOf20 >= 12.0) return "GOOD";
        if (averageOutOf20 >= 10.0) return "PASS";
        return "FAIL";
    }
}
