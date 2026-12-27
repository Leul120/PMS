package com.procurement.procurementservice.dto;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.util.List; import java.util.Map;
@Data public class OfficialDocumentIssueRequest {
 @NotNull private Long templateId; private Long stampId; @NotBlank private String entityType; @NotNull private Long entityId;
 private Long transitionId;
 private Map<String,String> variables; private List<OfficialDocumentSignatoryDto> signatories;
}
