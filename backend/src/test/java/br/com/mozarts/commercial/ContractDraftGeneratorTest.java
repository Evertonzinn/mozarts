package br.com.mozarts.commercial;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

class ContractDraftGeneratorTest {
    @Test void longScopeUsesExplicitReferenceWithoutTruncatingCommercialHeader(){
        var id=UUID.randomUUID();
        var proposal=new CommercialService.Proposal(id,UUID.randomUUID(),2,UUID.randomUUID(),null,null,
            "Cliente de teste","cliente@example.invalid","Campanha", "a".repeat(3000),LocalDate.of(2027,1,1),
            new BigDecimal("900.00"),new BigDecimal("50.00"),new BigDecimal("850.00"),
            "ACCEPTED","",2,null,OffsetDateTime.now());
        var items=IntStream.range(0,30).mapToObj(i->new CommercialService.Line(UUID.randomUUID(),"Serviço "+i+" "+"x".repeat(140),1,new BigDecimal("30.00"))).toList();
        var d=ContractDraftGenerator.generate(new CommercialService.Detail(proposal,items),LocalDate.of(2027,1,1),LocalDate.of(2027,2,1));
        assertThat(d.scopeByReference()).isTrue();
        assertThat(d.header()).contains("Cliente de teste","cliente@example.invalid","R$ 850,00",id.toString(),"01/01/2027","01/02/2027");
        assertThat(d.clauses()).contains("não foi reproduzido","anexo");
        assertThat(ContractDraftGenerator.combine(d,d.clauses()).length()).isLessThanOrEqualTo(5000);
        assertThatThrownBy(()->ContractDraftGenerator.combine(d,"x".repeat(d.maxClausesLength()+1))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->ContractDraftGenerator.combine(d," ")).isInstanceOf(ResponseStatusException.class);
    }
}
