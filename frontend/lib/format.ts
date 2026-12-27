/** Tenant-aware money and date formatting. */

export type OrgFormatSettings = {
  currency?: string | null;
  locale?: string | null;
  dateFormat?: string | null;
  timezone?: string | null;
  language?: string | null;
};

let cached: OrgFormatSettings = {};

/** Call after loading org settings (e.g. settings page / app shell). */
export function setOrgFormatSettings(next: OrgFormatSettings) {
  cached = {
    currency: next.currency?.trim() || cached.currency,
    locale: next.locale?.trim() || cached.locale,
    dateFormat: next.dateFormat?.trim() || cached.dateFormat,
    timezone: next.timezone?.trim() || cached.timezone,
    language: next.language?.trim() || cached.language,
  };
}

export function getOrgFormatSettings(): OrgFormatSettings {
  return { ...cached };
}

function resolveLocale(explicit?: string | null): string {
  if (explicit?.trim()) return explicit.trim();
  if (cached.locale?.trim()) return cached.locale.trim();
  if (typeof navigator !== "undefined" && navigator.language) return navigator.language;
  return "en-US";
}

function resolveCurrency(explicit?: string | null): string {
  const c = (explicit || cached.currency || "USD").trim().toUpperCase();
  return c || "USD";
}

/** Format a monetary amount using tenant currency (or override). */
export function formatMoney(
  amount: number | string | null | undefined,
  currency?: string | null,
  options?: { locale?: string | null; maximumFractionDigits?: number }
): string {
  const n = typeof amount === "string" ? Number(amount) : Number(amount ?? 0);
  const value = Number.isFinite(n) ? n : 0;
  const cur = resolveCurrency(currency);
  const locale = resolveLocale(options?.locale);
  try {
    return new Intl.NumberFormat(locale, {
      style: "currency",
      currency: cur,
      maximumFractionDigits: options?.maximumFractionDigits ?? 2,
    }).format(value);
  } catch {
    return `${cur} ${value.toLocaleString(locale, { maximumFractionDigits: 2 })}`;
  }
}

function parseDate(value: string | number | Date | null | undefined): Date | null {
  if (value == null || value === "") return null;
  if (value instanceof Date) return Number.isNaN(value.getTime()) ? null : value;
  const d = new Date(value);
  return Number.isNaN(d.getTime()) ? null : d;
}

/** Short date for tables (tenant locale). */
export function formatDate(
  value: string | number | Date | null | undefined,
  options?: { locale?: string | null }
): string {
  const d = parseDate(value);
  if (!d) return "—";
  return d.toLocaleDateString(resolveLocale(options?.locale), {
    year: "numeric",
    month: "short",
    day: "numeric",
  });
}

/** Date + time for audit / detail panes. */
export function formatDateTime(
  value: string | number | Date | null | undefined,
  options?: { locale?: string | null }
): string {
  const d = parseDate(value);
  if (!d) return "—";
  return d.toLocaleString(resolveLocale(options?.locale), {
    year: "numeric",
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

/** Compact money for KPI chips (e.g. $1.2M / €450K). */
export function formatCompactMoney(
  amount: number | string | null | undefined,
  currency?: string | null
): string {
  const n = typeof amount === "string" ? Number(amount) : Number(amount ?? 0);
  const value = Number.isFinite(n) ? n : 0;
  const abs = Math.abs(value);
  const cur = resolveCurrency(currency);
  const locale = resolveLocale();
  let scaled = value;
  let suffix = "";
  if (abs >= 1_000_000) {
    scaled = value / 1_000_000;
    suffix = "M";
  } else if (abs >= 1_000) {
    scaled = value / 1_000;
    suffix = "K";
  }
  try {
    const base = new Intl.NumberFormat(locale, {
      style: "currency",
      currency: cur,
      maximumFractionDigits: suffix ? 1 : 0,
      minimumFractionDigits: 0,
    }).format(scaled);
    return suffix ? `${base}${suffix}` : base;
  } catch {
    const num = scaled.toLocaleString(locale, { maximumFractionDigits: suffix ? 1 : 0 });
    return suffix ? `${cur} ${num}${suffix}` : `${cur} ${num}`;
  }
}
