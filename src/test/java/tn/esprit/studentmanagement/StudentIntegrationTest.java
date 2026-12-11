package tn.esprit.studentmanagement;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;

import tn.esprit.studentmanagement.dto.StudentDTO;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test d'integration HTTP reel (Tomcat + Spring + JPA + MySQL).
 * Verifie le CRUD complet expose par StudentController en DTO.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StudentIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    private String baseUrl() {
        return "http://localhost:" + port + "/student/students";
    }

    @Test
    void studentCrud_shouldWorkEndToEnd() {
        String email = "integration." + System.currentTimeMillis() + "@example.com";

        // CREATE
        StudentDTO request = new StudentDTO(null, "Integration", "Test", email,
                "0102030405", LocalDate.of(2000, 1, 15), "Tunis", null);
        ResponseEntity<StudentDTO> createResp =
                restTemplate.postForEntity(baseUrl() + "/createStudent", request, StudentDTO.class);
        assertEquals(HttpStatus.OK, createResp.getStatusCode());
        assertNotNull(createResp.getBody());
        assertNotNull(createResp.getBody().idStudent());
        assertEquals(email, createResp.getBody().email());
        Long id = createResp.getBody().idStudent();

        // GET
        ResponseEntity<StudentDTO> getResp =
                restTemplate.getForEntity(baseUrl() + "/getStudent/" + id, StudentDTO.class);
        assertEquals(HttpStatus.OK, getResp.getStatusCode());
        assertEquals("Integration", getResp.getBody().firstName());

        // UPDATE
        StudentDTO updateReq = new StudentDTO(id, "Integration", "Updated", email,
                "0102030405", LocalDate.of(2000, 1, 15), "Sfax", null);
        ResponseEntity<StudentDTO> updateResp = restTemplate.exchange(
                baseUrl() + "/updateStudent", HttpMethod.PUT,
                new HttpEntity<>(updateReq), StudentDTO.class);
        assertEquals(HttpStatus.OK, updateResp.getStatusCode());
        assertEquals("Updated", updateResp.getBody().lastName());
        assertEquals("Sfax", updateResp.getBody().address());

        // GET ALL
        ResponseEntity<StudentDTO[]> allResp =
                restTemplate.getForEntity(baseUrl() + "/getAllStudents", StudentDTO[].class);
        assertEquals(HttpStatus.OK, allResp.getStatusCode());
        assertTrue(allResp.getBody().length >= 1);

        // DELETE
        restTemplate.delete(baseUrl() + "/deleteStudent/" + id);

        // GET AFTER DELETE (comportement existant : null)
        ResponseEntity<StudentDTO> afterDelete =
                restTemplate.getForEntity(baseUrl() + "/getStudent/" + id, StudentDTO.class);
        assertEquals(HttpStatus.OK, afterDelete.getStatusCode());
        assertNull(afterDelete.getBody());
    }
}
