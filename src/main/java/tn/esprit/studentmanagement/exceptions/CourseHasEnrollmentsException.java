package tn.esprit.studentmanagement.exceptions;

public class CourseHasEnrollmentsException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public CourseHasEnrollmentsException(Long id) {
        super("Course " + id + " cannot be deleted because it has enrollments");
    }
}
