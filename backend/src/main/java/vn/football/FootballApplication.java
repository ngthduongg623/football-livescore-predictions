package vn.football;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class FootballApplication {

    public static void main(String[] args) {
        // pgJDBC sends the JVM time zone to PostgreSQL during the connection handshake.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(FootballApplication.class, args);
    }
}
