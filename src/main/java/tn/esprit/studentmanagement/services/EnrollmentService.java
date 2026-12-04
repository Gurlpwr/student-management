package tn.esprit.studentmanagement.services;

import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import tn.esprit.studentmanagement.entities.Enrollment;
import tn.esprit.studentmanagement.repositories.EnrollmentRepository;

import java.util.List;
import java.util.NoSuchElementException;

@Log4j2
@Service
public class EnrollmentService implements IEnrollment {

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Override
    public List<Enrollment> getAllEnrollments() {
        log.debug("Fetching all enrollments");

        List<Enrollment> enrollments = enrollmentRepository.findAll();

        log.info("Fetched {} enrollments", enrollments.size());
        return enrollments;
    }

    @Override
    public Enrollment getEnrollmentById(Long idEnrollment) {
        log.debug("Fetching enrollment with id={}", idEnrollment);

        try {
            return enrollmentRepository.findById(idEnrollment).get();
        } catch (NoSuchElementException ex) {
            log.error("Enrollment not found with id " + idEnrollment, ex);
            throw ex;
        }
    }

    @Override
    public Enrollment saveEnrollment(Enrollment enrollment) {
        log.info("Saving enrollment");

        try {
            Enrollment savedEnrollment = enrollmentRepository.save(enrollment);
            log.debug("Saved enrollment with id={}", savedEnrollment.getIdEnrollment());
            return savedEnrollment;
        } catch (DataAccessException ex) {
            log.error("Could not save enrollment", ex);
            throw ex;
        }
    }

    @Override
    public void deleteEnrollment(Long idEnrollment) {
        log.info("Deleting enrollment with id={}", idEnrollment);

        try {
            enrollmentRepository.deleteById(idEnrollment);
        } catch (DataAccessException ex) {
            log.error("Could not delete enrollment with id=" + idEnrollment, ex);
            throw ex;
        }
    }
}