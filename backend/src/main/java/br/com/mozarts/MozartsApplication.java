package br.com.mozarts;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class MozartsApplication {
    public static void main(String[] args) {
        if ("true".equals(System.getenv("MOZART_MIGRATION_ONLY"))) {
            DatabaseMigration.run();
            return;
        }
        var context=SpringApplication.run(MozartsApplication.class, args);
        if (context.getEnvironment().getProperty("mozart.bootstrap.enabled",Boolean.class,false)) {
            context.close();
        }
    }
}
