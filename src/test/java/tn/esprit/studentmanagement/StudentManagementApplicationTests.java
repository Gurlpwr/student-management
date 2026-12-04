package tn.esprit.studentmanagement;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import tn.esprit.studentmanagement.config.MySqlTestConfiguration;

@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(MySqlTestConfiguration.class)
class StudentManagementApplicationTests {

    @Test
    void contextLoads() {
    }

}
