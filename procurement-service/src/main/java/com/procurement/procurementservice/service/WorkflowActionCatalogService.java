package com.procurement.procurementservice.service;
import com.procurement.procurementservice.dto.WorkflowActionDto;
import org.springframework.stereotype.Service;
import java.util.List;
@Service public class WorkflowActionCatalogService {
 public List<WorkflowActionDto> available() { return List.of(
  action("REQUEST_APPROVAL","Request approval","Approval","Send the record to configured approvers",false), action("APPROVE","Approve","Approval","Record an approval decision",false), action("REJECT","Reject","Approval","Record a rejection decision",false), action("RETURN_FOR_CORRECTION","Return for correction","Approval","Return the record to an earlier state",false), action("ESCALATE","Escalate","Approval","Escalate a pending item",false),
  action("CREATE_RFQ","Create RFQ","Sourcing","Create a sourcing request",false), action("PUBLISH_RFQ","Publish RFQ","Sourcing","Publish an RFQ to eligible vendors",false), action("EVALUATE_BIDS","Evaluate bids","Sourcing","Start bid evaluation",true), action("AWARD_BID","Award bid","Sourcing","Award the selected vendor bid",true),
  action("CREATE_PURCHASE_ORDER","Create purchase order","Procurement","Create a purchase order",false), action("ACKNOWLEDGE_PO","Acknowledge purchase order","Procurement","Record vendor acknowledgement",false), action("CREATE_CHANGE_ORDER","Create change order","Procurement","Request a PO amendment",true),
  action("RECORD_DELIVERY","Record delivery","Fulfilment","Record delivered goods or services",true), action("RECORD_INSPECTION","Record inspection","Fulfilment","Record quality/acceptance inspection",true), action("VALIDATE_INVOICE","Validate invoice","Finance","Run invoice and three-way-match validation",true), action("OPEN_DISPUTE","Open dispute","Finance","Open a payment or invoice dispute",true), action("MARK_PAID","Mark paid","Finance","Record payment completion",false),
  action("ISSUE_LETTER","Issue official letter","Documents","Render, stamp, and issue an immutable official document",true), action("REQUEST_SIGNATURES","Request signatures","Documents","Collect configured signatory approvals",true), action("ARCHIVE_DOCUMENT","Archive document","Documents","Archive the issued record",false),
  action("SEND_NOTIFICATION","Send notification","Communication","Notify configured users or roles",false), action("EXPORT_TO_ERP","Export to ERP","Integration","Queue an ERP export",false), action("ADJUST_INVENTORY","Adjust inventory","Inventory","Create an inventory adjustment",true)
 ); }
 private WorkflowActionDto action(String key,String label,String category,String description,boolean documents){return WorkflowActionDto.builder().key(key).label(label).category(category).description(description).requiresDocument(documents).build();}
}
