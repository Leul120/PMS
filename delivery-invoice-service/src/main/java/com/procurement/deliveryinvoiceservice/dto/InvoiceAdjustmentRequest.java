package com.procurement.deliveryinvoiceservice.dto;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
@Data public class InvoiceAdjustmentRequest {
 @NotBlank private String type; @NotNull @Positive private BigDecimal amount;
 @NotBlank private String reference; @NotBlank private String reason;
 private Long documentId;
}
