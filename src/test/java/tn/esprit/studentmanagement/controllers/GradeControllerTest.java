package tn.esprit.studentmanagement.controllers;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tn.esprit.studentmanagement.dto.CourseExamResultResponse;
import tn.esprit.studentmanagement.dto.GradeRequest;
import tn.esprit.studentmanagement.dto.GradeResponse;
import tn.esprit.studentmanagement.dto.StudentGpaResponse;
import tn.esprit.studentmanagement.entities.ExamType;
import tn.esprit.studentmanagement.exceptions.GradeExceptionHandler;
import tn.esprit.studentmanagement.exceptions.GradeNotFoundException;
import tn.esprit.studentmanagement.exceptions.InvalidGradeException;
import tn.esprit.studentmanagement.services.IGradeService;

import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(GradeController.class)
@Import(GradeExceptionHandler.class)
class GradeControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private IGradeService gradeService;

    private final GradeRequest sampleRequest = new GradeRequest(
            1L, 10L, 16.0, 20.0, 1.5, ExamType.FINAL, "S1", LocalDate.of(2026, 12, 1), "Well done"
    );

    private final GradeResponse sampleResponse = new GradeResponse(
            100L, 1L, "Yasmine Ben Ali", 10L, "DEV101", "DevOps", 4,
            16.0, 20.0, 16.0, 1.5, ExamType.FINAL, "S1", LocalDate.of(2026, 12, 1), "Well done"
    );

    @Test
    void createGradeReturns201AndLocation() throws Exception {
        when(gradeService.createGrade(any(GradeRequest.class))).thenReturn(sampleResponse);

        mvc.perform(post("/grades")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleRequest)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/grades/100")))
                .andExpect(jsonPath("$.idGrade").value(100))
                .andExpect(jsonPath("$.courseCode").value("DEV101"))
                .andExpect(jsonPath("$.normalizedScoreOutOf20").value(16.0));
    }

    @Test
    void getAllGradesReturns200() throws Exception {
        when(gradeService.getAllGrades()).thenReturn(List.of(sampleResponse));

        mvc.perform(get("/grades"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idGrade").value(100));
    }

    @Test
    void getGradeByIdReturns200() throws Exception {
        when(gradeService.getGradeById(100L)).thenReturn(sampleResponse);

        mvc.perform(get("/grades/100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentName").value("Yasmine Ben Ali"));
    }

    @Test
    void getGradesByStudentAndCourseReturn200() throws Exception {
        when(gradeService.getGradesByStudent(1L)).thenReturn(List.of(sampleResponse));
        when(gradeService.getGradesByCourse(10L)).thenReturn(List.of(sampleResponse));

        mvc.perform(get("/grades/student/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].studentId").value(1));

        mvc.perform(get("/grades/course/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].courseId").value(10));
    }

    @Test
    void getStudentGpaReturns200() throws Exception {
        CourseExamResultResponse courseResult = new CourseExamResultResponse(
                10L, "DEV101", "DevOps", 4, 16.0, 4.0, true, List.of(sampleResponse)
        );
        StudentGpaResponse gpaResponse = new StudentGpaResponse(
                1L, "Yasmine Ben Ali", "S1", 1, 4, 4, 16.0, 4.0, "EXCELLENT", List.of(courseResult)
        );
        when(gradeService.computeStudentGpa(1L, "S1")).thenReturn(gpaResponse);

        mvc.perform(get("/grades/student/1/gpa").param("semester", "S1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gpa").value(4.0))
                .andExpect(jsonPath("$.standing").value("EXCELLENT"))
                .andExpect(jsonPath("$.totalCreditsEarned").value(4));
    }

    @Test
    void updateAndDeleteGradeReturn200And204() throws Exception {
        when(gradeService.updateGrade(eq(100L), any(GradeRequest.class))).thenReturn(sampleResponse);

        mvc.perform(put("/grades/100")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idGrade").value(100));

        mvc.perform(delete("/grades/100"))
                .andExpect(status().isNoContent());

        verify(gradeService).deleteGrade(100L);
    }

    @Test
    void exceptionsMapTo404And400() throws Exception {
        when(gradeService.getGradeById(999L)).thenThrow(new GradeNotFoundException("Grade not found"));
        when(gradeService.createGrade(any(GradeRequest.class))).thenThrow(new InvalidGradeException("score invalid"));

        mvc.perform(get("/grades/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mvc.perform(post("/grades")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
