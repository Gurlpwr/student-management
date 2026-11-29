package tn.esprit.studentmanagement.controllers;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tn.esprit.studentmanagement.dto.CourseRequest;
import tn.esprit.studentmanagement.dto.CourseResponse;
import tn.esprit.studentmanagement.exceptions.CourseExceptionHandler;
import tn.esprit.studentmanagement.exceptions.CourseHasEnrollmentsException;
import tn.esprit.studentmanagement.exceptions.CourseNotFoundException;
import tn.esprit.studentmanagement.exceptions.DuplicateCourseException;
import tn.esprit.studentmanagement.services.ICourseService;

import java.util.List;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CourseController.class)
@Import(CourseExceptionHandler.class)
class CourseControllerTest {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private ICourseService service;

    private final CourseRequest request = new CourseRequest("DevOps", "DEV101", 4, "CI/CD");
    private final CourseResponse response = new CourseResponse(1L, "DevOps", "DEV101", 4, "CI/CD");

    @Test
    void createReturns201AndLocation() throws Exception {
        when(service.createCourse(request)).thenReturn(response);
        mvc.perform(post("/courses").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/courses/1")))
                .andExpect(jsonPath("$.idCourse").value(1))
                .andExpect(jsonPath("$.code").value("DEV101"));
    }

    @Test
    void listReturns200AndArray() throws Exception {
        when(service.getAllCourses()).thenReturn(List.of(response));
        mvc.perform(get("/courses")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("DEV101"));
    }

    @Test
    void getByIdReturns200() throws Exception {
        when(service.getCourseById(1L)).thenReturn(response);
        mvc.perform(get("/courses/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("DevOps"));
    }

    @Test
    void getByCodeReturns200() throws Exception {
        when(service.getCourseByCode("dev101")).thenReturn(response);
        mvc.perform(get("/courses/code/dev101")).andExpect(status().isOk())
                .andExpect(jsonPath("$.idCourse").value(1));
    }

    @Test
    void updateReturns200() throws Exception {
        CourseRequest update = new CourseRequest("Advanced DevOps", "DEV101", 5, null);
        when(service.updateCourse(1L, update)).thenReturn(new CourseResponse(1L, "Advanced DevOps", "DEV101", 5, null));
        mvc.perform(put("/courses/1").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.credit").value(5));
    }

    @Test
    void deleteReturns204() throws Exception {
        mvc.perform(delete("/courses/1")).andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(service).deleteCourse(1L);
    }

    @Test
    void duplicateReturns409() throws Exception {
        when(service.createCourse(request)).thenThrow(new DuplicateCourseException("DEV101"));
        mvc.perform(post("/courses").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void missingCourseReturns404() throws Exception {
        when(service.getCourseById(99L)).thenThrow(new CourseNotFoundException("Course not found"));
        mvc.perform(get("/courses/99")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void enrolledCourseReturns409() throws Exception {
        doThrow(new CourseHasEnrollmentsException(1L)).when(service).deleteCourse(1L);
        mvc.perform(delete("/courses/1")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void invalidRequestReturns400WithFieldErrors() throws Exception {
        CourseRequest invalid = new CourseRequest("", "", -1, null);
        mvc.perform(post("/courses").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.code").exists())
                .andExpect(jsonPath("$.errors.credit").exists());
        verifyNoInteractions(service);
    }

    @Test
    void missingCreditReturns400() throws Exception {
        mvc.perform(post("/courses").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CourseRequest("DevOps", "DEV101", null, null))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.credit").exists());
        verifyNoInteractions(service);
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        mvc.perform(post("/courses").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(service);
    }

    @Test
    void invalidIdReturns400() throws Exception {
        mvc.perform(get("/courses/abc")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(service);
    }

    @Test
    void databaseConstraintConflictReturns409() throws Exception {
        when(service.createCourse(request)).thenThrow(new DataIntegrityViolationException("constraint"));
        mvc.perform(post("/courses").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
    }
}
