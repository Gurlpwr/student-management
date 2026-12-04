package tn.esprit.studentmanagement.entities;

import jakarta.persistence.*;
import lombok.*;

import java.util.List;

@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@ToString
public class Course {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idCourse;
    @Column(nullable = false)
    private String name;
    @Column(nullable = false, unique = true)
    private String code;           // exemple : CS101
    private int credit;            // nombre de crédits
    private String description;

    @ToString.Exclude
    @OneToMany(mappedBy = "course")
    private List<Enrollment> enrollments;

}
