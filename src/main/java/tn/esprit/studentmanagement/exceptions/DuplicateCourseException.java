package tn.esprit.studentmanagement.exceptions;

public class DuplicateCourseException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public DuplicateCourseException(String code) {
        super("A course with code " + code + " already exists");
    }
}
