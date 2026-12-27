package com.procurement.procurementservice.service;

import com.procurement.procurementservice.entity.PunchoutSession;
import com.procurement.procurementservice.entity.PunchoutSupplierConnection;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Builds a minimal PunchOutSetupRequest cXML document for browser Form POST to a supplier.
 */
@Component
public class PunchoutCxmlBuilder {

    public String buildSetupRequest(
            PunchoutSupplierConnection conn,
            PunchoutSession session,
            String browserFormPostUrl,
            String payloadId) {
        String fromId = escape(StringUtils.hasText(conn.getFromIdentity()) ? conn.getFromIdentity() : "ProcureProBuyer");
        String toId = escape(StringUtils.hasText(conn.getToIdentity()) ? conn.getToIdentity() : "SupplierNetwork");
        String secret = escape(StringUtils.hasText(conn.getSharedSecret()) ? conn.getSharedSecret() : "punchout");
        String cookie = escape(session.getBuyerCookie() != null ? session.getBuyerCookie() : session.getSessionToken());
        String token = escape(session.getSessionToken());
        String postUrl = escape(browserFormPostUrl);
        String pid = escape(StringUtils.hasText(payloadId) ? payloadId : UUID.randomUUID().toString());
        String ts = OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);

        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE cXML SYSTEM "http://xml.cxml.org/schemas/cXML/1.2.014/cXML.dtd">
            <cXML payloadID="%s" timestamp="%s" xml:lang="en-US">
              <Header>
                <From><Credential domain="NetworkID"><Identity>%s</Identity></Credential></From>
                <To><Credential domain="NetworkID"><Identity>%s</Identity></Credential></To>
                <Sender>
                  <Credential domain="NetworkID">
                    <Identity>%s</Identity>
                    <SharedSecret>%s</SharedSecret>
                  </Credential>
                  <UserAgent>ProcurePro Punchout/1.0</UserAgent>
                </Sender>
              </Header>
              <Request>
                <PunchOutSetupRequest operation="create">
                  <BuyerCookie>%s</BuyerCookie>
                  <Extrinsic name="UserEmail">buyer@procurepro.local</Extrinsic>
                  <Extrinsic name="SessionToken">%s</Extrinsic>
                  <BrowserFormPost><URL>%s</URL></BrowserFormPost>
                  <SupplierSetup><URL>%s</URL></SupplierSetup>
                </PunchOutSetupRequest>
              </Request>
            </cXML>
            """.formatted(
            pid, ts, fromId, toId, fromId, secret, cookie, token, postUrl,
            escape(StringUtils.hasText(conn.getSupplierPunchoutUrl()) ? conn.getSupplierPunchoutUrl() : "")
        ).trim();
    }

    public String extractSharedSecret(String xml) {
        if (xml == null) return null;
        int start = xml.indexOf("<SharedSecret>");
        int end = xml.indexOf("</SharedSecret>");
        if (start < 0 || end < 0 || end <= start) return null;
        return xml.substring(start + "<SharedSecret>".length(), end).trim();
    }

    private static String escape(String value) {
        if (value == null) return "";
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;");
    }
}
