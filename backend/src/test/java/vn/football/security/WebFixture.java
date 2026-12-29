package vn.football.security;

import org.junit.jupiter.api.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.web.context.ConfigurableWebApplicationContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.postgresql.PostgreSQLContainer;
import vn.football.FootballApplication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class WebFixture {
    final PostgreSQLContainer pg = new PostgreSQLContainer("postgres:19.0").withDatabaseName("football_demo");
    protected ConfigurableWebApplicationContext app;
    protected MockMvc mvc;

    @org.junit.jupiter.api.io.TempDir static java.nio.file.Path dir;

    protected String origin() { return "http://localhost:3000"; }

    @BeforeAll void start() throws Exception {
        var keys = java.security.KeyPairGenerator.getInstance("RSA").generateKeyPair();
        var encoder = java.util.Base64.getEncoder();
        java.nio.file.Files.write(dir.resolve("private"), encoder.encode(keys.getPrivate().getEncoded()));
        java.nio.file.Files.write(dir.resolve("public"), encoder.encode(keys.getPublic().getEncoded()));
        pg.start();
        app = (ConfigurableWebApplicationContext) new SpringApplicationBuilder(FootballApplication.class)
            .profiles("demo").run("--auth.origin="+origin(),"--server.port=0","--auth.worker=false","--auth.private-path="+dir.resolve("private"),"--auth.public-path="+dir.resolve("public"),
                "--spring.datasource.url="+pg.getJdbcUrl(),"--spring.datasource.username="+pg.getUsername(),
                "--spring.datasource.password="+pg.getPassword());
        mvc = MockMvcBuilders.webAppContextSetup(app).apply(springSecurity()).build();
    }

    @AfterAll void stop() {
        if (app != null) app.close();
        pg.stop();
    }
}
