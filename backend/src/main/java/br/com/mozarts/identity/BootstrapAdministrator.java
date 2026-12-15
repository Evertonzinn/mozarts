package br.com.mozarts.identity;

import java.io.Console;
import java.util.Arrays;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnNotWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnNotWebApplication
@ConditionalOnProperty(name="mozart.bootstrap.enabled",havingValue="true")
public class BootstrapAdministrator implements ApplicationRunner {
    private final IdentityService identity;
    public BootstrapAdministrator(IdentityService identity) { this.identity=identity; }

    @Override public void run(ApplicationArguments args) {
        Console console=System.console();
        if (console==null) throw new IllegalStateException("Bootstrap exige terminal interativo.");
        String email=console.readLine("E-mail do administrador: ");
        String name=console.readLine("Nome: ");
        char[] password=console.readPassword("Senha (14+ caracteres, até 72 bytes UTF-8): ");
        char[] confirm=console.readPassword("Repita a senha: ");
        try {
            if (email==null || name==null || password==null || confirm==null || !Arrays.equals(password,confirm))
                throw new IllegalArgumentException("Dados incompletos ou senhas diferentes.");
            identity.bootstrap(email,name,new String(password));
            console.printf("Administrador inicial criado.%n");
        } finally {
            if (password!=null) Arrays.fill(password,'\0');
            if (confirm!=null) Arrays.fill(confirm,'\0');
        }
    }
}
