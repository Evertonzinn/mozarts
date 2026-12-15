package br.com.mozarts.commercial;

import java.util.UUID;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProposalDelivery {
    private static final Logger LOG=LoggerFactory.getLogger(ProposalDelivery.class);
    private final CommercialService service;
    private final ProposalAcceptance acceptance;
    private final JavaMailSender sender;
    private final boolean enabled;
    private final String from;
    private final Semaphore permits=new Semaphore(2);
    public ProposalDelivery(CommercialService service,ProposalAcceptance acceptance,JavaMailSender sender,@Value("${mozart.mail.enabled:false}") boolean enabled,
        @Value("${mozart.mail.from}") String from){this.service=service;this.acceptance=acceptance;this.sender=sender;this.enabled=enabled;this.from=from;}
    public record Result(String status){}
    public Result send(UUID actor,UUID id,long version){
        if(!enabled)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Envio de e-mail desabilitado.");
        if(!permits.tryAcquire())throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Envios ocupados. Tente novamente.");
        try{
            // Prepare before reservation to avoid reserving a broken PDF. Reservation rechecks state/version.
            var preview=service.detail(actor,id);
            var share=acceptance.enabled()?acceptance.issue(actor,id,version):null;
            byte[] pdf=share==null?ProposalPdf.render(preview):java.util.Base64.getDecoder().decode(share.pdfBase64());
            var detail=service.reserveMail(actor,id,version);
            boolean ok=false;
            try{
                var mime=sender.createMimeMessage();
                var helper=new MimeMessageHelper(mime,true,"UTF-8");
                helper.setFrom(from);helper.setTo(detail.proposal().customerEmail());
                helper.setSubject("MozArt | Proposta comercial");
                helper.setText("Olá. Segue em anexo a proposta comercial da MozArt. Consulte o escopo, investimento e prazo de validade no documento."+(share==null?"":"\n\nPara revisar e aceitar sua proposta, acesse:\n"+share.url()+"\n\nEste link é individual e deve ser mantido em sigilo."));
                helper.addAttachment("mozart-proposta-"+id+".pdf",new ByteArrayResource(pdf),"application/pdf");
                sender.send(mime);ok=true;
            }catch(Exception ex){LOG.warn("Proposal SMTP outcome uncertain: {}",ex.getClass().getSimpleName());}
            service.finishMail(actor,id,ok);
            return new Result(ok?"SUBMITTED":"UNCERTAIN");
        }finally{permits.release();}
    }
}
