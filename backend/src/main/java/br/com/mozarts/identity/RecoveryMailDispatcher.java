package br.com.mozarts.identity;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class RecoveryMailDispatcher {
    private static final Logger LOG=LoggerFactory.getLogger(RecoveryMailDispatcher.class);
    private final PasswordRecoveryService recovery;
    private final JavaMailSender sender;
    private final boolean enabled;
    private final String from;
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0L,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(32),r->{
            Thread t=new Thread(r,"mozart-recovery-mail");t.setDaemon(true);return t;
        },new ThreadPoolExecutor.AbortPolicy());

    public RecoveryMailDispatcher(PasswordRecoveryService recovery,JavaMailSender sender,
        @Value("${mozart.mail.enabled:false}") boolean enabled,
        @Value("${mozart.mail.from}") String from,
        @Value("${spring.mail.password:}") String key) {
        this.recovery=recovery;this.sender=sender;this.enabled=enabled;this.from=from;
        if(enabled && (key.isBlank() || !from.matches("[A-Za-z0-9._+-]+@mozarts\\.com\\.br")))
            throw new IllegalStateException("Configure uma chave SMTP exclusiva e remetente MozArt.");
    }
    public boolean enabled() { return enabled; }

    public void submit(String email) {
        if(!enabled) return;
        try { worker.execute(()->deliver(email)); }
        catch(RejectedExecutionException ex) { LOG.warn("Recovery queue unavailable"); }
    }
    private void deliver(String email) {
        PasswordRecoveryService.Delivery delivery=null;
        try {
            var result=recovery.issue(email);
            if(result.isEmpty()) return;
            delivery=result.get();
            SimpleMailMessage message=new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(delivery.email());
            message.setSubject("MozArt | Recuperação de acesso");
            message.setText("""
                MOZART — Área de acesso

                Foi solicitada a redefinição da senha da sua conta.

                Código de recuperação:
                %s

                O código é válido por 15 minutos e pode ser utilizado uma única vez.
                Abra a página de acesso da MozArt, selecione Esqueci minha senha
                e depois Já tenho um código. Defina uma nova senha.
                Não compartilhe este código.

                Se você não solicitou a alteração, ignore este e-mail.

                MozArt | One World Software
                """.formatted(delivery.code()));
            sender.send(message);
            LOG.info("Recovery message submitted to SMTP");
        } catch(RuntimeException ex) {
            // Never log SMTP exceptions, recipient, credentials or raw reset code.
            LOG.warn("Recovery delivery failed: {}",ex.getClass().getSimpleName());
            if(delivery!=null) {
                try { recovery.invalidateFailedDelivery(delivery); }
                catch(RuntimeException ignored) { LOG.warn("Recovery token invalidation failed"); }
            }
        }
    }
    @PreDestroy public void close() { worker.shutdownNow(); }
}
