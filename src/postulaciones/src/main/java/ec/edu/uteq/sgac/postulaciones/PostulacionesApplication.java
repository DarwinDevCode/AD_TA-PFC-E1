package ec.edu.uteq.sgac.postulaciones;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class PostulacionesApplication {
    public static void main(String[] args) {
        SpringApplication.run(PostulacionesApplication.class, args);
    }
}
