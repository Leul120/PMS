/**
 * AI-Synapse Frontend Client
 * Lightweight client for tracking frontend events to AI-Synapse platform.
 * Uses axios (already a frontend dependency) to send events via HTTP.
 */

import axios from 'axios';

export interface SynapseEvent {
  source: string;
  endpoint: string;
  method: string;
  status_code?: number;
  latency_ms?: number;
  payload?: any;
  timestamp?: string;
  error_message?: string;
  stack_trace?: string;
  error_type?: string;
  environment?: string;
  version?: string;
  tags?: Record<string, string>;
  repository_name?: string;
}

export interface SynapseConfig {
  coreUrl?: string;
  debug?: boolean;
  environment?: string;
  version?: string;
  repositoryName?: string;
}

class AISynapseFrontendClient {
  private config: Required<SynapseConfig>;
  private eventQueue: SynapseEvent[] = [];
  private flushInterval: NodeJS.Timeout | null = null;
  private readonly FLUSH_INTERVAL_MS = 5000;
  private readonly MAX_QUEUE_SIZE = 50;

  constructor(config: SynapseConfig = {}) {
    this.config = {
      coreUrl: config.coreUrl || process.env.NEXT_PUBLIC_AISYNAPSE_CORE_URL || 'http://localhost:8081',
      debug: config.debug || false,
      environment: config.environment || process.env.NEXT_PUBLIC_SYNAPSE_ENVIRONMENT || 'development',
      version: config.version || process.env.NEXT_PUBLIC_APP_VERSION || '1.0.0',
      repositoryName: config.repositoryName || process.env.NEXT_PUBLIC_SYNAPSE_REPOSITORY_NAME || 'Leul120/PMS',
    };

    this.log('AI-Synapse Frontend Client initialized', this.config);

    // Start periodic flush in browser environment
    if (typeof window !== 'undefined') {
      this.startPeriodicFlush();
    }
  }

  private log(...args: any[]) {
    if (this.config.debug) {
      console.log('[AI-Synapse Frontend]', ...args);
    }
  }

  private startPeriodicFlush() {
    this.flushInterval = setInterval(() => {
      this.flush();
    }, this.FLUSH_INTERVAL_MS);
  }

  async sendEvent(event: Partial<SynapseEvent>): Promise<void> {
    const fullEvent: SynapseEvent = {
      source: event.source || 'frontend',
      endpoint: event.endpoint || '/',
      method: event.method || 'GET',
      status_code: event.status_code,
      latency_ms: event.latency_ms,
      payload: event.payload || {},
      timestamp: event.timestamp || new Date().toISOString(),
      environment: this.config.environment,
      version: this.config.version,
      repository_name: this.config.repositoryName,
      error_message: event.error_message,
      stack_trace: event.stack_trace,
      error_type: event.error_type,
      tags: event.tags || {},
    };

    this.log('Sending event:', fullEvent);

    // Add to queue for batch sending
    this.eventQueue.push(fullEvent);

    if (this.eventQueue.length >= this.MAX_QUEUE_SIZE) {
      await this.flush();
    }
  }

  async trackRequest(options: {
    source: string;
    endpoint: string;
    method: string;
    statusCode: number;
    latencyMs: number;
    request?: any;
    response?: any;
    tags?: Record<string, string>;
  }): Promise<void> {
    await this.sendEvent({
      source: options.source,
      endpoint: options.endpoint,
      method: options.method,
      status_code: options.statusCode,
      latency_ms: options.latencyMs,
      payload: {
        request: options.request,
        response: options.response,
      },
      tags: options.tags,
    });
  }

  async trackError(options: {
    source: string;
    endpoint: string;
    error: Error;
    context?: any;
    tags?: Record<string, string>;
  }): Promise<void> {
    await this.sendEvent({
      source: options.source,
      endpoint: options.endpoint,
      method: 'ERROR',
      status_code: 500,
      error_message: options.error.message,
      stack_trace: options.error.stack,
      error_type: options.error.name,
      payload: { context: options.context },
      tags: options.tags,
    });
  }

  async flush(): Promise<void> {
    if (this.eventQueue.length === 0) return;

    const events = [...this.eventQueue];
    this.eventQueue = [];

    try {
      // Send events as a batch or individually
      for (const event of events) {
        await axios.post(`${this.config.coreUrl}/api/synapse/events`, event, {
          headers: { 'Content-Type': 'application/json' },
          timeout: 5000,
        });
      }
      this.log(`Flushed ${events.length} events to AI-Synapse`);
    } catch (error) {
      // Re-queue events on failure
      this.eventQueue.unshift(...events);
      this.log('Failed to flush events, re-queued');
    }
  }

  destroy() {
    if (this.flushInterval) {
      clearInterval(this.flushInterval);
      this.flushInterval = null;
    }
  }
}

// Singleton instance
let synapseClient: AISynapseFrontendClient | null = null;

export function getSynapseClient(config?: SynapseConfig): AISynapseFrontendClient {
  if (!synapseClient) {
    synapseClient = new AISynapseFrontendClient(config);
  }
  return synapseClient;
}

export const synapse = getSynapseClient();

/**
 * Next.js middleware helper: track API route requests
 */
export function createApiTrackingHandler(handler: any, source: string = 'frontend-api') {
  return async (req: any, res: any) => {
    const start = Date.now();
    try {
      await handler(req, res);
    } finally {
      const latency = Date.now() - start;
      // Track the request (non-blocking)
      synapse.trackRequest({
        source,
        endpoint: req.url || '/',
        method: req.method || 'GET',
        statusCode: res.statusCode || 200,
        latencyMs: latency,
      }).catch(() => {}); // Silently fail to not impact API responses
    }
  };
}