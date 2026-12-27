"use client";

import { useEffect } from "react";
import { Sidebar } from "@/components/sidebar";
import { Header } from "@/components/header";
import { settingsApi } from "@/lib/api";
import { setOrgFormatSettings } from "@/lib/format";

export function DashboardLayout({ children }: { children: React.ReactNode }) {
  useEffect(() => {
    let cancelled = false;
    settingsApi
      .getSettings()
      .then((settings) => {
        if (cancelled || !settings) return;
        setOrgFormatSettings({
          currency: settings.currency,
          timezone: settings.timezone,
          dateFormat: settings.dateFormat,
          language: settings.language,
          locale: settings.locale,
        });
      })
      .catch(() => {
        /* keep defaults */
      });
    return () => {
      cancelled = true;
    };
  }, []);

  return (
    <div className="flex min-h-screen">
      <Sidebar />
      <div className="flex flex-1 flex-col">
        <Header />
        <main className="flex-1 overflow-auto p-4 sm:p-6">{children}</main>
      </div>
    </div>
  );
}
