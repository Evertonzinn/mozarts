package br.com.mozarts.commercial;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Configuration
@EnableScheduling
class AcceptanceScheduling {}

@Component
public class AcceptanceNotice {
 private static final Logger LOG=LoggerFactory.getLogger(AcceptanceNotice.class);
 private final JdbcTemplate db;private final JavaMailSender sender;private final boolean enabled;private final String from,to;
 public AcceptanceNotice(JdbcTemplate db,JavaMailSender sender,@Value("${mozart.mail.enabled:false}") boolean enabled,
  @Value("${mozart.mail.from}") String from,@Value("${mozart.crm.notify-to:}") String to){
  this.db=db;this.sender=sender;this.enabled=enabled&&!to.isBlank();this.from=from;this.to=to;
 }
 @Scheduled(fixedDelay=15000,initialDelay=5000)
 public void sendPending(){
  if(!enabled)return;
  db.update("update mozart.com_acceptance set notice_status='UNCERTAIN',notice_updated_at=now() where notice_status='SENDING' and notice_updated_at<now()-interval '10 minutes'");
  var ids=db.query("""
   update mozart.com_acceptance set notice_status='SENDING',notice_updated_at=now()
   where proposal_id=(select proposal_id from mozart.com_acceptance where notice_status='PENDING' order by accepted_at limit 1 for update skip locked)
   and notice_status='PENDING' returning proposal_id
   """,(r,n)->r.getObject(1,UUID.class));
  for(UUID id:ids){
   boolean ok=false;
   try{var mail=new SimpleMailMessage();mail.setFrom(from);mail.setTo(to);mail.setSubject("MozArt | Proposta aceita!");
    mail.setText("Uma proposta comercial foi aceita online. Acesse Propostas & contratos no Workspace para consultar o aceite e preparar o contrato. Referência: "+id);
    sender.send(mail);ok=true;
   }catch(RuntimeException e){LOG.warn("Acceptance notice outcome uncertain: {}",e.getClass().getSimpleName());}
   db.update("update mozart.com_acceptance set notice_status=?,notice_updated_at=now() where proposal_id=? and notice_status='SENDING'",ok?"SUBMITTED":"UNCERTAIN",id);
  }
 }
}
