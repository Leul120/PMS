"use client";

import { useEffect, useRef, useState } from "react";
import { useParams, useRouter } from "next/navigation";
import { punchoutApi } from "@/lib/api";
import { formatMoney } from "@/lib/format";
import { Button } from "@/components/ui/button";
import { Loader2, Store } from "lucide-react";

/**
 * EXTERNAL punchout launch:
 * - STUB: simulate supplier cart → POST PunchOutOrderMessage cXML
 * - HTTP: auto browser Form POST of PunchOutSetupRequest to supplier URL
 */
export default function PunchoutLaunchPage() {
  const params = useParams();
  const router = useRouter();
  const sessionToken = String(params.token || "");
  const formRef = useRef<HTMLFormElement>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [stub, setStub] = useState(true);
  const [supplierUrl, setSupplierUrl] = useState<string | null>(null);
  const [setupCxml, setSetupCxml] = useState("");
  const [browserFormPostUrl, setBrowserFormPostUrl] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [qty, setQty] = useState(1);

  useEffect(() => {
    if (!sessionToken) return;
    punchoutApi.getLaunch(sessionToken)
      .then((payload) => {
        setStub(!!payload.stub);
        setSupplierUrl(payload.supplierPunchoutUrl || null);
        setSetupCxml(payload.setupCxml || "");
        setBrowserFormPostUrl(payload.browserFormPostUrl || "");
        setLoading(false);
        if (!payload.stub && payload.supplierPunchoutUrl && payload.setupCxml) {
          // Defer Form POST so React can mount the form.
          setTimeout(() => formRef.current?.submit(), 80);
        }
      })
      .catch((err) => {
        setError(err instanceof Error ? err.message : "Invalid punchout launch");
        setLoading(false);
      });
  }, [sessionToken]);

  async function simulateReturn() {
    setSubmitting(true);
    setError(null);
    try {
      const xml = `<?xml version="1.0" encoding="UTF-8"?>
<cXML payloadID="sim-${Date.now()}" timestamp="${new Date().toISOString()}">
  <Header>
    <From><Credential domain="NetworkID"><Identity>SupplierNetwork</Identity></Credential></From>
    <To><Credential domain="NetworkID"><Identity>ProcureProBuyer</Identity></Credential></To>
    <Sender>
      <Credential domain="NetworkID">
        <Identity>SupplierNetwork</Identity>
      </Credential>
      <UserAgent>ProcurePro Stub Supplier</UserAgent>
    </Sender>
  </Header>
  <Message>
    <PunchOutOrderMessage>
      <BuyerCookie>${sessionToken}</BuyerCookie>
      <Extrinsic name="SessionToken">${sessionToken}</Extrinsic>
      <ItemIn quantity="${qty}">
        <ItemID><SupplierPartID>EXT-SKU-100</SupplierPartID></ItemID>
        <ItemDetail>
          <UnitPrice><Money currency="USD">49.99</Money></UnitPrice>
          <Description xml:lang="en">External catalog item (stub)</Description>
          <UnitOfMeasure>EA</UnitOfMeasure>
        </ItemDetail>
      </ItemIn>
    </PunchOutOrderMessage>
  </Message>
</cXML>`;
      const result = await punchoutApi.orderMessageCxml(xml);
      window.location.href = result.redirectUrl || "/requisitions";
    } catch (err) {
      setError(err instanceof Error ? err.message : "Simulate return failed");
      setSubmitting(false);
    }
  }

  if (loading) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-gray-50">
        <Loader2 className="h-6 w-6 animate-spin text-gray-400" />
      </div>
    );
  }

  if (error && stub) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-gray-50 p-4">
        <div className="max-w-md w-full border rounded bg-white p-4 text-sm">
          <p className="font-medium text-red-600 mb-2">Punchout launch failed</p>
          <p className="text-gray-600 text-xs mb-3">{error}</p>
          <Button size="sm" variant="outline" onClick={() => router.push("/requisitions")}>
            Back to requisitions
          </Button>
        </div>
      </div>
    );
  }

  if (!stub && supplierUrl && setupCxml) {
    return (
      <div className="min-h-screen flex flex-col items-center justify-center bg-gray-50 gap-3 p-4">
        <Loader2 className="h-6 w-6 animate-spin text-gray-400" />
        <p className="text-xs text-gray-600">Redirecting to supplier catalog…</p>
        <form ref={formRef} method="POST" action={supplierUrl}>
          <input type="hidden" name="cXML-urlencoded" value={setupCxml} />
          <noscript>
            <button type="submit">Continue to supplier</button>
          </noscript>
        </form>
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-gray-50 flex items-center justify-center p-4">
      <div className="w-full max-w-lg border rounded bg-white shadow-sm p-5 space-y-4">
        <div className="flex items-center gap-2">
          <Store className="h-5 w-5 text-indigo-600" />
          <div>
            <h1 className="text-sm font-semibold text-gray-900">Stub supplier catalog</h1>
            <p className="text-[11px] text-gray-500">
              Simulates an external punchout return via PunchOutOrderMessage cXML
            </p>
          </div>
        </div>
        <div className="rounded border border-gray-100 p-3 text-xs space-y-2">
          <p className="font-medium">External catalog item (stub)</p>
          <p className="text-gray-500">SKU EXT-SKU-100 · {formatMoney(49.99)}</p>
          <label className="flex items-center gap-2 text-gray-600">
            Qty
            <input
              type="number"
              min={1}
              className="h-7 w-16 border rounded px-2 text-xs"
              value={qty}
              onChange={(e) => setQty(Math.max(1, Number(e.target.value) || 1))}
            />
          </label>
        </div>
        {error && <p className="text-xs text-red-600">{error}</p>}
        <div className="flex gap-2">
          <Button size="sm" className="text-xs" disabled={submitting} onClick={simulateReturn}>
            {submitting && <Loader2 className="h-3.5 w-3.5 mr-1 animate-spin" />}
            Return cart → draft PR
          </Button>
          <Button size="sm" variant="outline" className="text-xs" onClick={() => router.push("/requisitions")}>
            Cancel
          </Button>
        </div>
        {browserFormPostUrl && (
          <p className="text-[10px] text-gray-400 break-all">
            BrowserFormPost: {browserFormPostUrl}
          </p>
        )}
      </div>
    </div>
  );
}
