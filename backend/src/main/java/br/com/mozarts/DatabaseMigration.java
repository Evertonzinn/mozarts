package br.com.mozarts;

import org.flywaydb.core.Flyway;

/** One-shot migration without starting the web application or mail workers. */
final class DatabaseMigration {
    private DatabaseMigration() {}
    static void run() {
        Flyway.configure()
            .dataSource(required("MOZART_DB_URL"), required("MOZART_MIGRATION_USER"), required("MOZART_MIGRATION_PASSWORD"))
            .defaultSchema("mozart")
            .schemas("mozart")
            .locations("classpath:db/migration")
            .createSchemas(false)
            .cleanDisabled(true)
            .validateOnMigrate(true)
            .load()
            .migrate();
    }
    private static String required(String name) {
        String value=System.getenv(name);
        if(value==null||value.isBlank())throw new IllegalStateException("Missing migration configuration: "+name);
        return value;
    }
}
