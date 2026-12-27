import type { Metadata } from "next";
import "./globals.css";
import { ThemeProvider } from "@/components/theme-provider";
import { Toaster } from "@/components/ui/toaster";
import { ProtectedRoute } from "@/components/protected-route";
import { ErrorBoundary } from "@/components/error-boundary";
import { SessionExpiryWarning } from "@/components/session-expiry-warning";
import { SynapseProvider } from "@/components/synapse-provider";

export const metadata: Metadata = {
  title: "ProcurePro - Enterprise Procurement Management",
  description: "Streamline your procurement process with RFQ management, vendor onboarding, purchase orders, and real-time analytics.",
  keywords: ["procurement", "RFQ", "vendor management", "purchase orders", "analytics"],
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en" suppressHydrationWarning>
      <body className="font-sans antialiased text-sm">
        <ThemeProvider
          attribute="class"
          defaultTheme="system"
          enableSystem
          disableTransitionOnChange={false}
        >
          <ErrorBoundary>
            <ProtectedRoute>
              <SynapseProvider>
                {children}
              </SynapseProvider>
            </ProtectedRoute>
          </ErrorBoundary>
          <SessionExpiryWarning />
          <Toaster />
        </ThemeProvider>
      </body>
    </html>
  );
}
