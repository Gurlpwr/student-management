package tn.esprit.studentmanagement.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.studentmanagement.dto.CourseRequest;
import tn.esprit.studentmanagement.dto.CourseResponse;
import tn.esprit.studentmanagement.entities.Course;
import tn.esprit.studentmanagement.exceptions.CourseHasEnrollmentsException;
import tn.esprit.studentmanagement.exceptions.CourseNotFoundException;
import tn.esprit.studentmanagement.exceptions.DuplicateCourseException;
import tn.esprit.studentmanagement.mappers.CourseMapper;
import tn.esprit.studentmanagement.repositories.CourseRepository;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseServiceTest {
    @Mock
    private CourseRepository repository;
    private CourseService service;

    @BeforeEach
    void setUp() {
        service = new CourseService(repository, new CourseMapper());
    }

    private Course course() {
        Course course = new Course();
        course.setIdCourse(1L);
        course.setName("DevOps");
        course.setCode("DEV101");
        course.setCredit(4);
        course.setDescription("CI/CD");
        return course;
    }

    private CourseRequest request() {
        return new CourseRequest("DevOps", "DEV101", 4, "CI/CD");
    }

    @Test
    void createTrimsInputAndMapsSavedCourse() {
        when(repository.existsByCodeIgnoreCase("DEV101")).thenReturn(false);
        when(repository.saveAndFlush(any(Course.class))).thenAnswer(invocation -> {
            Course saved = invocation.getArgument(0);
            saved.setIdCourse(1L);
            return saved;
        });
        CourseResponse result = service.createCourse(new CourseRequest(" DevOps ", " DEV101 ", 4, " CI/CD "));
        assertThat(result).isEqualTo(new CourseResponse(1L, "DevOps", "DEV101", 4, "CI/CD"));
        verify(repository).saveAndFlush(argThat(c -> c.getCode().equals("DEV101") && c.getName().equals("DevOps")));
    }

    @Test
    void createRejectsDuplicateCode() {
        when(repository.existsByCodeIgnoreCase("DEV101")).thenReturn(true);
        assertThatThrownBy(() -> service.createCourse(request())).isInstanceOf(DuplicateCourseException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void getAllReturnsMappedCourses() {
        when(repository.findAll()).thenReturn(List.of(course()));
        assertThat(service.getAllCourses()).containsExactly(new CourseResponse(1L, "DevOps", "DEV101", 4, "CI/CD"));
    }

    @Test
    void getAllReturnsEmptyList() {
        when(repository.findAll()).thenReturn(List.of());
        assertThat(service.getAllCourses()).isEmpty();
    }

    @Test
    void getByIdReturnsCourse() {
        when(repository.findById(1L)).thenReturn(Optional.of(course()));
        assertThat(service.getCourseById(1L).code()).isEqualTo("DEV101");
    }

    @Test
    void getByIdRejectsUnknownCourse() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getCourseById(99L)).isInstanceOf(CourseNotFoundException.class);
    }

    @Test
    void getByCodeTrimsInputAndDelegatesCaseInsensitiveSearch() {
        when(repository.findByCodeIgnoreCase("dev101")).thenReturn(Optional.of(course()));
        assertThat(service.getCourseByCode(" dev101 ").idCourse()).isEqualTo(1L);
    }

    @Test
    void getByCodeRejectsUnknownCode() {
        when(repository.findByCodeIgnoreCase("UNKNOWN")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getCourseByCode("UNKNOWN")).isInstanceOf(CourseNotFoundException.class);
    }

    @Test
    void updateKeepsIdAndAllowsOwnCode() {
        Course existing = course();
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.existsByCodeIgnoreCaseAndIdCourseNot("DEV101", 1L)).thenReturn(false);
        when(repository.saveAndFlush(existing)).thenReturn(existing);
        CourseResponse result = service.updateCourse(1L, new CourseRequest("Advanced DevOps", "DEV101", 5, null));
        assertThat(result).isEqualTo(new CourseResponse(1L, "Advanced DevOps", "DEV101", 5, null));
    }

    @Test
    void updateRejectsCodeOwnedByAnotherCourse() {
        when(repository.findById(1L)).thenReturn(Optional.of(course()));
        when(repository.existsByCodeIgnoreCaseAndIdCourseNot("OTHER", 1L)).thenReturn(true);
        assertThatThrownBy(() -> service.updateCourse(1L, new CourseRequest("DevOps", "OTHER", 4, null)))
                .isInstanceOf(DuplicateCourseException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void updateRejectsUnknownId() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateCourse(99L, request())).isInstanceOf(CourseNotFoundException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void deleteRemovesCourseWithoutEnrollments() {
        Course existing = course();
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.countEnrollments(1L)).thenReturn(0L);
        service.deleteCourse(1L);
        verify(repository).delete(existing);
        verify(repository).flush();
    }

    @Test
    void deleteRejectsCourseWithEnrollments() {
        when(repository.findById(1L)).thenReturn(Optional.of(course()));
        when(repository.countEnrollments(1L)).thenReturn(2L);
        assertThatThrownBy(() -> service.deleteCourse(1L)).isInstanceOf(CourseHasEnrollmentsException.class);
        verify(repository, never()).delete(any(Course.class));
        verify(repository, never()).flush();
    }

    @Test
    void deleteRejectsUnknownId() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteCourse(99L)).isInstanceOf(CourseNotFoundException.class);
        verify(repository, never()).delete(any(Course.class));
    }
}
