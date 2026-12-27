"use client";

import { Suspense, useEffect } from "react";
import { useRouter, useSearchParams } from "next/navigation";

function ProcurementRedirectInner() {
  const router = useRouter();
  const searchParams = useSearchParams();

  useEffect(() => {
    const q = new URLSearchParams(searchParams.toString());
    if (!q.has("tab")) q.set("tab", "approve");
    router.replace(`/orders?${q.toString()}`);
  }, [router, searchParams]);

  return null;
}

/** Legacy PO Approval URL — redirects into unified Orders workspace. */
export default function ProcurementRedirectPage() {
  return (
    <Suspense fallback={null}>
      <ProcurementRedirectInner />
    </Suspense>
  );
}
