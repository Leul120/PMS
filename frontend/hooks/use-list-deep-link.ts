import { useEffect, useRef } from "react";
import { useSearchParams, usePathname, useRouter } from "next/navigation";

type ItemMatcher<T> = (item: T, value: string, paramName: string) => boolean;
type ItemResolver<T> = (paramName: string, value: string) => Promise<T | null | undefined>;

const DEFAULT_PARAM_NAMES = ["id", "poId", "vendorId", "disputeId"];

const defaultMatcher = <T,>(item: T, value: string, paramName: string): boolean => {
  const record = item as Record<string, unknown>;
  if (paramName === "poId") {
    return String(record.poId ?? record.purchaseOrderId ?? "") === value;
  }
  if (paramName === "vendorId") {
    return String(record.vendorId ?? record.id ?? "") === value;
  }
  if (paramName === "disputeId") {
    return String(record.disputeId ?? record.id ?? "") === value;
  }
  return (
    String(record.id ?? "") === value ||
    String(record.rfqId ?? "") === value ||
    String(record.requisitionId ?? "") === value ||
    String(record.poId ?? "") === value ||
    String(record.itemId ?? "") === value
  );
};

/**
 * Opens a list detail when the page loads with notification deep-link query params.
 * Strips those params after opening so closing the detail dialog does not re-trigger it.
 *
 * Order: list match → optional resolve (fetch-by-id / by-po) → optional onMiss (create / banner).
 */
export function useListDeepLink<T>(
  items: T[],
  loading: boolean,
  onOpen: (item: T) => void,
  options?: {
    paramNames?: string[];
    match?: ItemMatcher<T>;
    /** Fetch when the current page has no match (pagination / filters). */
    resolve?: ItemResolver<T>;
    onMiss?: (paramName: string, value: string) => void;
  },
) {
  const searchParams = useSearchParams();
  const pathname = usePathname();
  const router = useRouter();
  const handledKeyRef = useRef<string | null>(null);
  const onOpenRef = useRef(onOpen);
  const onMissRef = useRef(options?.onMiss);
  const resolveRef = useRef(options?.resolve);
  onOpenRef.current = onOpen;
  onMissRef.current = options?.onMiss;
  resolveRef.current = options?.resolve;

  const paramNames = options?.paramNames ?? DEFAULT_PARAM_NAMES;
  const match = options?.match ?? defaultMatcher;

  useEffect(() => {
    if (loading) return;

    let cancelled = false;

    async function run() {
      let deepLinkKey: string | null = null;
      let matchedItem: T | undefined;
      let missParam: string | null = null;
      let missValue: string | null = null;

      for (const paramName of paramNames) {
        const value = searchParams.get(paramName);
        if (!value) continue;
        const found = items.find((item) => match(item, value, paramName));
        if (found) {
          deepLinkKey = `${paramName}=${value}`;
          matchedItem = found;
          break;
        }
        if (!missParam) {
          missParam = paramName;
          missValue = value;
        }
      }

      if (matchedItem && deepLinkKey) {
        if (handledKeyRef.current === deepLinkKey) return;
        handledKeyRef.current = deepLinkKey;
        onOpenRef.current(matchedItem);
        router.replace(pathname, { scroll: false });
        return;
      }

      if (!missParam || !missValue) {
        handledKeyRef.current = null;
        return;
      }

      const missKey = `${missParam}=${missValue}`;
      const resolvingKey = `resolving:${missKey}`;
      const missHandledKey = `miss:${missKey}`;
      if (
        handledKeyRef.current === missKey ||
        handledKeyRef.current === resolvingKey ||
        handledKeyRef.current === missHandledKey
      ) {
        return;
      }

      if (resolveRef.current) {
        handledKeyRef.current = resolvingKey;
        try {
          const fetched = await resolveRef.current(missParam, missValue);
          if (cancelled) return;
          if (fetched) {
            handledKeyRef.current = missKey;
            onOpenRef.current(fetched);
            router.replace(pathname, { scroll: false });
            return;
          }
        } catch {
          /* fall through to onMiss */
        }
        if (cancelled) return;
      }

      if (onMissRef.current) {
        handledKeyRef.current = missHandledKey;
        onMissRef.current(missParam, missValue);
        router.replace(pathname, { scroll: false });
        return;
      }

      handledKeyRef.current = null;
    }

    void run();
    return () => {
      cancelled = true;
    };
  }, [loading, items, searchParams, pathname, router, paramNames, match]);
}
