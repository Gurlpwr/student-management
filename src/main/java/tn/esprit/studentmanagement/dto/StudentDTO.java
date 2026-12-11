package tn.esprit.studentmanagement.dto;

import java.time.LocalDate;

/**
 * Contrat REST du module Student.
 * On n'expose jamais directement l'entite JPA (ni ses relations Department/Enrollment).
 */
public record StudentDTO(
        Long idStudent,
        String firstName,
        String lastName,
        String email,
        String phone,
        LocalDate dateOfBirth,
        String address,
        Long departmentId
) {
}
