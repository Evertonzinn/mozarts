package br.com.mozarts.commercial;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Deterministic draft based on the accepted commercial snapshot; not an electronic signature. */
public final class ContractDraftGenerator {
    private static final int MAX_TERMS=5000;
    private static final String SEPARATOR="\n\n";
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private ContractDraftGenerator(){}
    public record Draft(String header,String clauses,int maxClausesLength,boolean scopeByReference){}
    private static String brl(BigDecimal n){
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(n).replace('\u00a0',' ').replace('\u202f',' ');
    }
    private static String line(String value){return value.replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]+"," ").strip();}
    public static Draft generate(CommercialService.Detail detail,LocalDate start,LocalDate end){
        var p=detail.proposal();
        String header="""
            PRESTAÇÃO DE SERVIÇOS — IDENTIFICAÇÃO COMERCIAL
            Marca prestadora: MozArt
            Cliente / contato: %s
            E-mail: %s
            Proposta aceita: %s
            Referência: %s | Revisão %d
            Valor total contratado: %s
            Vigência: de %s a %s.
            """.formatted(line(p.customerName()),line(p.customerEmail()),line(p.title()),p.id(),p.revision(),brl(p.total()),DATE.format(start),DATE.format(end)).strip();
        StringBuilder items=new StringBuilder();
        for(var item:detail.items()){
            items.append("- ").append(line(item.title())).append(" | Quantidade: ").append(item.quantity())
                .append(" | Unitário: ").append(brl(item.unitPrice())).append('\n');
        }
        String object="QUALIFICAÇÃO DAS PARTES\nPrestadora: [razão social ou nome, documento, endereço e representante].\nContratante: [razão social ou nome, documento, endereço e representante].\n\n1. OBJETO E ESCOPO\nA prestação compreende os serviços e condições da proposta aceita acima identificada, que deverá acompanhar este instrumento como anexo.";
        String scope=object+"\n"+items.toString().strip();
        if(!p.terms().isBlank())scope+="\nCondições registradas na proposta:\n"+p.terms();
        String rest="""
            2. INVESTIMENTO E PAGAMENTO
            O valor total é o indicado na identificação comercial. A forma, os vencimentos e eventuais parcelas devem corresponder ao que as partes acordarem, observadas as condições da proposta aceita.

            3. EXECUÇÃO E RESPONSABILIDADES
            A prestadora executará o escopo acordado. O cliente disponibilizará as informações e materiais necessários e indicará um contato para aprovações. O cronograma e as entregas deverão observar a vigência e as condições acordadas.

            4. ALTERAÇÕES E APROVAÇÕES
            Alterações de escopo, prazo ou valor deverão ser acordadas pelas partes e registradas por escrito antes da execução adicional.

            5. CONFIDENCIALIDADE E MATERIAIS
            As partes deverão definir as condições de confidencialidade, uso de materiais, licenças e direitos sobre as entregas, respeitando os direitos de terceiros.

            6. ENCERRAMENTO
            As condições de encerramento, cancelamento e obrigações remanescentes deverão ser definidas pelas partes antes da assinatura.

            7. FORMALIZAÇÃO
            Completar a identificação jurídica das partes, representantes, condições específicas de pagamento e demais disposições aplicáveis. Esta minuta exige revisão e concordância das partes antes da assinatura.
            """.strip();
        int max=MAX_TERMS-header.length()-SEPARATOR.length();
        String clauses=scope+SEPARATOR+rest;
        boolean byReference=clauses.length()>max;
        if(byReference)clauses=object+"\nO detalhamento integral dos itens e condições consta no anexo da revisão aceita; não foi reproduzido nesta minuta por limite de espaço."+SEPARATOR+rest;
        if(clauses.length()>max)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Não foi possível gerar a minuta dentro do limite de texto.");
        return new Draft(header,clauses,max,byReference);
    }
    public static String combine(Draft draft,String clauses){
        String body=clauses.strip();
        if(body.isBlank()||body.length()>draft.maxClausesLength())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Revise os termos e respeite o limite de caracteres da minuta.");
        return draft.header()+SEPARATOR+body;
    }
}
