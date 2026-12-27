'use client';

import React, { useEffect, useState, useCallback, createContext, useContext } from 'react';
import { synapse, getSynapseClient } from '@/lib/synapse';

interface SynapseProviderProps {
  children: React.ReactNode;
}

const SynapseContext = createContext<{
  isReady: boolean;
  trackPageView: (path: string) => void;
  trackError: (error: Error, context?: any) => void;
}>({
  isReady: false,
  trackPageView: () => {},
  trackError: () => {},
});

export function SynapseProvider({ children }: SynapseProviderProps) {
  const [isReady, setIsReady] = useState(false);

  useEffect(() => {
    // Initialize the Synapse client on mount
    const client = getSynapseClient({
      environment: process.env.NEXT_PUBLIC_SYNAPSE_ENVIRONMENT || 'development',
      version: process.env.NEXT_PUBLIC_APP_VERSION || '1.0.0',
    });

    // Track initial page view
    client
      .sendEvent({
        source: 'pms-frontend',
        endpoint: window.location.pathname,
        method: 'PAGE_VIEW',
        status_code: 200,
        payload: {
          path: window.location.pathname,
          referrer: document.referrer,
          userAgent: navigator.userAgent,
        },
        tags: {
          source: 'frontend',
          type: 'page_view',
        },
      })
      .catch(() => {})
      .finally(() => setIsReady(true));
  }, []);

  const trackPageView = useCallback(
    (path: string) => {
      synapse
        .sendEvent({
          source: 'pms-frontend',
          endpoint: path,
          method: 'PAGE_VIEW',
          status_code: 200,
          payload: { path },
          tags: { source: 'frontend', type: 'page_view' },
        })
        .catch(() => {});
    },
    [synapse]
  );

  const trackError = useCallback(
    (error: Error, context?: any) => {
      synapse
        .trackError({
          source: 'pms-frontend',
          endpoint: window.location.pathname,
          error,
          context,
          tags: { source: 'frontend', type: 'error' },
        })
        .catch(() => {});
    },
    [synapse]
  );

  return (
    <SynapseContext.Provider value={{ isReady, trackPageView, trackError }}>
      {children}
    </SynapseContext.Provider>
  );
}

export function useSynapse() {
  return useContext(SynapseContext);
}