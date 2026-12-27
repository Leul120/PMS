package com.procurement.procurementservice.service;
import com.lowagie.text.*; import com.lowagie.text.pdf.PdfWriter;
import com.github.jknack.handlebars.Handlebars;
import com.procurement.procurementservice.entity.*; import com.procurement.procurementservice.repository.*;
import com.procurement.procurementservice.dto.OfficialDocumentSignatoryDto;
import lombok.RequiredArgsConstructor; import org.springframework.stereotype.Service; import org.springframework.transaction.annotation.Transactional;
import java.io.*; import java.security.*; import java.time.*; import java.util.*;
@Service @RequiredArgsConstructor public class OfficialDocumentIssueService {
 private final OfficialDocumentAssetRepository assets; private final IssuedOfficialDocumentRepository issued; private final WorkflowTransitionRepository transitions;
 @Transactional public IssuedOfficialDocument issue(Long tenantId,Long templateId,Long stampId,Long transitionId,String entityType,Long entityId,Map<String,String> variables,java.util.List<OfficialDocumentSignatoryDto> signatories,Long userId) {
  OfficialDocumentAsset template=assets.findByIdAndTenantId(templateId,tenantId).orElseThrow(()->new IllegalArgumentException("Template not found"));
  if(!"TEMPLATE".equals(template.getAssetType())||!template.isActive()) throw new IllegalArgumentException("Template is not active");
  OfficialDocumentAsset stamp=stampId==null?null:assets.findByIdAndTenantId(stampId,tenantId).orElseThrow(()->new IllegalArgumentException("Stamp not found"));
  if (transitionId != null) { WorkflowTransition transition=transitions.findByIdAndTenantId(transitionId,tenantId).orElseThrow(()->new IllegalArgumentException("Workflow transition not found")); if (!"ISSUE_LETTER".equals(transition.getActionKey())) throw new IllegalArgumentException("Transition is not configured to issue a letter"); if (transition.getTemplateKey()!=null&&!transition.getTemplateKey().equals(template.getAssetKey())) throw new IllegalArgumentException("Template is not permitted by this transition"); if (transition.getStampKey()!=null&&(stamp==null||!transition.getStampKey().equals(stamp.getAssetKey()))) throw new IllegalArgumentException("Stamp is required by this transition"); }
  String text=renderTemplate(template.getEditableContent(), variables);
  String summary=signatories==null?"":signatories.stream().filter(s->s.getName()!=null&&!s.getName().isBlank()).map(s->s.getAction()+": "+s.getName()+(s.getTitle()==null?"":" ("+s.getTitle()+")")).collect(java.util.stream.Collectors.joining("; "));
  String reference="DOC-"+tenantId+"-"+String.format("%06d",issued.countByTenantId(tenantId)+1); byte[] pdf=pdf(reference,text,stamp,summary);
  IssuedOfficialDocument d=new IssuedOfficialDocument(); d.setTenantId(tenantId); d.setReferenceNumber(reference); d.setTemplateId(templateId); d.setStampId(stampId); d.setEntityType(entityType.trim().toUpperCase()); d.setEntityId(entityId); d.setPdfContent(pdf); d.setSha256(hash(pdf)); d.setSignatorySummary(summary); d.setIssuedBy(userId); return issued.save(d);
 }
 private byte[] pdf(String reference,String text,OfficialDocumentAsset stamp,String signatures) { try { ByteArrayOutputStream out=new ByteArrayOutputStream(); Document d=new Document(PageSize.A4,45,45,45,45); PdfWriter.getInstance(d,out); d.open(); d.add(new Paragraph(reference,FontFactory.getFont(FontFactory.HELVETICA_BOLD,10))); for(String line:text.split("\\r?\\n")) d.add(new Paragraph(line,FontFactory.getFont(FontFactory.HELVETICA,11))); if(!signatures.isBlank()) d.add(new Paragraph("\nSignatories: "+signatures)); if(stamp!=null) { Image image=Image.getInstance(stamp.getBinaryContent()); image.scaleToFit(120,120); image.setAlignment(Element.ALIGN_RIGHT); d.add(image); } d.close(); return out.toByteArray(); } catch(Exception e){throw new IllegalArgumentException("Could not render official document",e);} }
 private String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(Exception e){throw new IllegalStateException(e);}}
 private String renderTemplate(String source, Map<String,String> variables) { try { return new Handlebars().compileInline(source == null ? "" : source).apply(variables == null ? Map.of() : variables); } catch (Exception e) { throw new IllegalArgumentException("Invalid letter template: " + e.getMessage(), e); } }
}
