package br.com.mozarts.crm;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class LeadMailNotifier {
    private static final Logger LOG=LoggerFactory.getLogger(LeadMailNotifier.class);
    private final JavaMailSender sender;
    private final boolean enabled;
    private final String from,to;
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0L,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(16),r->{Thread t=new Thread(r,"mozart-crm-mail");t.setDaemon(true);return t;});
    public LeadMailNotifier(JavaMailSender sender,@Value("${mozart.mail.enabled:false}") boolean enabled,
        @Value("${mozart.mail.from}") String from,@Value("${mozart.crm.notify-to:}") String to){
        this.sender=sender;this.enabled=enabled&&!to.isBlank();this.from=from;this.to=to;
    }
    public void newBriefing(){
        if(!enabled)return;
        try{worker.execute(()->{
            try{var m=new SimpleMailMessage();m.setFrom(from);m.setTo(to);m.setSubject("MozArt | Novo briefing comercial");
                m.setText("Uma nova solicitação foi registrada no CRM da MozArt. Acesse sua conta para consultar os detalhes. Nenhum dado do potencial cliente é incluído neste aviso.");
                sender.send(m);LOG.info("CRM notification submitted to SMTP");
            }catch(RuntimeException ex){LOG.warn("CRM notification failed: {}",ex.getClass().getSimpleName());}
        });}catch(RejectedExecutionException ex){LOG.warn("CRM notification queue unavailable");}
    }
    @PreDestroy public void close(){worker.shutdownNow();}
}
