package com.procurement.procurementservice.controller;

import com.procurement.procurementservice.dto.*;
import com.procurement.procurementservice.service.PunchoutService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/procurement/punchout")
@RequiredArgsConstructor
public class PunchoutController {

    private final PunchoutService punchoutService;

    @PostMapping("/setup")
    public ResponseEntity<PunchoutSetupResponse> setup(
            @RequestBody(required = false) PunchoutSetupRequest request,
            @AuthenticationPrincipal Long userId) {
        if (userId == null) throw new RuntimeException("Authentication required");
        return ResponseEntity.ok(punchoutService.setup(
            request != null ? request : new PunchoutSetupRequest(), userId));
    }

    @GetMapping("/sessions/{id}")
    public ResponseEntity<PunchoutSessionResponse> getSession(@PathVariable Long id) {
        return ResponseEntity.ok(punchoutService.getSession(id));
    }

    /** Public: stub hosted catalog for a punchout session. */
    @GetMapping("/site/{sessionToken}")
    public ResponseEntity<Map<String, Object>> site(@PathVariable String sessionToken) {
        List<PunchoutCatalogItemResponse> catalog = punchoutService.catalog(sessionToken);
        return ResponseEntity.ok(Map.of(
            "sessionToken", sessionToken,
            "catalog", catalog
        ));
    }

    /** Public: launch payload for EXTERNAL punchout (Form POST or stub simulate). */
    @GetMapping("/site/{sessionToken}/launch")
    public ResponseEntity<PunchoutLaunchResponse> launch(@PathVariable String sessionToken) {
        return ResponseEntity.ok(punchoutService.launchPayload(sessionToken));
    }

    /** Public: replace cart lines for the session. */
    @PostMapping("/site/{sessionToken}/cart")
    public ResponseEntity<List<PunchoutCatalogItemResponse>> saveCart(
            @PathVariable String sessionToken,
            @RequestBody List<PunchoutOrderMessageRequest.Line> lines) {
        return ResponseEntity.ok(punchoutService.saveCart(sessionToken, lines));
    }

    /** Public JSON PunchOutOrderMessage twin → draft PR. */
    @PostMapping("/orderMessage")
    public ResponseEntity<PunchoutOrderMessageResponse> orderMessage(
            @Valid @RequestBody PunchoutOrderMessageRequest request) {
        return ResponseEntity.ok(punchoutService.submitOrderMessage(request));
    }

    /** Public minimal cXML PunchOutOrderMessage → draft PR. */
    @PostMapping(value = "/cxml/orderMessage",
        consumes = { MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE, "application/xml", "text/xml", MediaType.ALL_VALUE })
    public ResponseEntity<PunchoutOrderMessageResponse> cxmlOrderMessage(@RequestBody String xml) {
        return ResponseEntity.ok(punchoutService.submitCxml(xml));
    }
}
