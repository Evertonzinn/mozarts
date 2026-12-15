package br.com.mozarts.commercial;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class ProposalPdf {
    private ProposalPdf(){}
    private static String brl(BigDecimal value){return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(value).replace('\u00a0',' ');}
    private static String safe(PDFont font,String text)throws IOException{
        StringBuilder out=new StringBuilder();
        for(int cp:text.codePoints().toArray()){
            if(cp=='\n'||cp=='\r'||cp=='\t'){out.append(cp=='\n'?'\n':' ');continue;}
            String s=new String(Character.toChars(cp));
            try{font.encode(s);out.append(s);}catch(IllegalArgumentException ex){out.append("[U+").append(Integer.toHexString(cp).toUpperCase(Locale.ROOT)).append("]");}
        }
        return out.toString();
    }
    private static List<String> wrap(PDFont font,String input,float size,float width)throws IOException{
        List<String> lines=new ArrayList<>();
        for(String para:safe(font,input).split("\n",-1)){
            StringBuilder line=new StringBuilder();
            for(int cp:para.codePoints().toArray()){
                String c=new String(Character.toChars(cp));
                if(line.length()>0&&font.getStringWidth(line.toString()+c)*size/1000>width){
                    int split=line.lastIndexOf(" ");
                    if(split>0){lines.add(line.substring(0,split));line.delete(0,split+1);}
                    else{lines.add(line.toString());line.setLength(0);}
                }
                line.append(c);
            }
            lines.add(line.toString());
        }
        return lines;
    }
    private record Row(String text,boolean bold,float size){}
    public static byte[] render(CommercialService.Detail detail){return render(detail,null);}
    public static byte[] render(CommercialService.Detail detail,String acceptUrl){
        var p=detail.proposal();
        List<Row> rows=new ArrayList<>();
        rows.add(new Row("Proposta comercial | Revisão "+p.revision(),true,20));
        rows.add(new Row("Referência: "+p.id(),false,9));
        rows.add(new Row("Situação: "+switch(p.status()){
            case "DRAFT" -> "RASCUNHO - NÃO EMITIDA";case "ISSUED" -> "Emitida";case "ACCEPTED" -> "Aceite registrado";
            case "REJECTED" -> "Recusada";case "VOID" -> "Cancelada";case "SUPERSEDED" -> "Substituída";default -> p.status();},true,11));
        rows.add(new Row(p.title(),true,16));rows.add(new Row("Cliente: "+p.customerName(),false,11));
        rows.add(new Row("Contato: "+p.customerEmail(),false,11));rows.add(new Row("Validade: "+p.validUntil().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")),false,11));
        rows.add(new Row("SERVIÇOS E INVESTIMENTO",true,12));
        for(var l:detail.items()){
            rows.add(new Row(l.title(),true,11));
            rows.add(new Row(l.quantity()+" un. x "+brl(l.unitPrice())+" = "+brl(l.unitPrice().multiply(BigDecimal.valueOf(l.quantity()))),false,11));
        }
        rows.add(new Row("Subtotal: "+brl(p.subtotal()),false,11));
        rows.add(new Row("Desconto: "+brl(p.discount()),false,11));
        rows.add(new Row("Investimento total: "+brl(p.total()),true,15));
        rows.add(new Row("ESCOPO E CONDIÇÕES",true,12));rows.add(new Row(p.terms().isBlank()?"Não informadas.":p.terms(),false,11));
        rows.add(new Row("Documento comercial. Não é nota fiscal nem assinatura eletrônica.",false,9));
        try(PDDocument doc=new PDDocument();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            PDFont normal=new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDFont bold=new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            List<Row> lines=new ArrayList<>();
            for(Row r:rows)for(String line:wrap(r.bold()?bold:normal,r.text(),r.size(),495))lines.add(new Row(line,r.bold(),r.size()));
            int index=0,pageNo=0;
            while(index<lines.size()){
                PDPage page=new PDPage(PDRectangle.A4);doc.addPage(page);pageNo++;
                try(PDPageContentStream stream=new PDPageContentStream(doc,page)){
                    float h=page.getMediaBox().getHeight();
                    stream.setNonStrokingColor(10/255f,44/255f,32/255f);stream.addRect(0,h-100,page.getMediaBox().getWidth(),100);stream.fill();
                    stream.setNonStrokingColor(213/255f,183/255f,128/255f);
                    write(stream,bold,27,48,h-49,"MozArt");
                    write(stream,normal,10,48,h-72,"DESIGN  |  PUBLICIDADE  |  ESTRATÉGIA");
                    float y=h-130;
                    while(index<lines.size()){
                        Row r=lines.get(index);float step=r.size()+7;
                        if(y-step<(acceptUrl==null?57:115))break;
                        stream.setNonStrokingColor(10/255f,44/255f,32/255f);write(stream,r.bold()?bold:normal,r.size(),48,y,r.text());y-=step;index++;
                    }
                    if(acceptUrl!=null&&index==lines.size()){
                        stream.setNonStrokingColor(10/255f,44/255f,32/255f);stream.addRect(48,57,260,36);stream.fill();
                        stream.setNonStrokingColor(213/255f,183/255f,128/255f);write(stream,bold,12,64,70,"REVISAR E ACEITAR PROPOSTA");
                        var annotation=new org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink();
                        annotation.setRectangle(new PDRectangle(48,57,260,36));
                        var action=new org.apache.pdfbox.pdmodel.interactive.action.PDActionURI();action.setURI(acceptUrl);annotation.setAction(action);
                        var border=new org.apache.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary();border.setWidth(0);annotation.setBorderStyle(border);
                        page.getAnnotations().add(annotation);
                    }
                    stream.setNonStrokingColor(100/255f,110/255f,105/255f);write(stream,normal,9,48,32,"MozArt  |  mozarts.com.br  |  Página "+pageNo);
                }
            }
            doc.save(bytes);return bytes.toByteArray();
        }catch(IOException|IllegalArgumentException e){throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"Não foi possível gerar o PDF.");}
    }
    private static void write(PDPageContentStream stream,PDFont font,float size,float x,float y,String text)throws IOException{
        stream.beginText();stream.setFont(font,size);stream.newLineAtOffset(x,y);stream.showText(safe(font,text));stream.endText();
    }
}
