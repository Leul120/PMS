// API client for backend integration
// Use relative /api path so requests go through Next.js rewrites to backend
const API_BASE_URL = '/api';

// ── Pagination ────────────────────────────────────────────────────────────────

export interface PagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

/** Unwraps a PagedResponse or plain array — handles both old and new backend responses. */
function unwrapPage<T>(data: PagedResponse<T> | T[]): T[] {
  if (Array.isArray(data)) return data;
  return data.content ?? [];
}

export interface ListQueryParams {
  page?: number;
  size?: number;
  search?: string;
  status?: string;
  statuses?: string[];
  vendorIds?: number[];
  vendorId?: number;
  categoryId?: number;
  sourcingType?: string;
  role?: string;
  accountStatus?: string;
  tenantId?: number;
  sort?: string;
}

function buildListQuery(params: ListQueryParams = {}): string {
  const q = new URLSearchParams();
  q.set('page', String(params.page ?? 0));
  q.set('size', String(params.size ?? 50));
  if (params.search?.trim()) q.set('search', params.search.trim());
  if (params.status && params.status !== 'ALL') q.set('status', params.status);
  if (params.statuses?.length) q.set('statuses', params.statuses.join(','));
  if (params.vendorIds?.length) {
    params.vendorIds.forEach((id) => q.append('vendorIds', String(id)));
  }
  if (params.vendorId != null) q.set('vendorId', String(params.vendorId));
  if (params.categoryId != null) q.set('categoryId', String(params.categoryId));
  if (params.sourcingType && params.sourcingType !== 'ALL') q.set('sourcingType', params.sourcingType);
  if (params.role && params.role !== 'ALL') q.set('role', params.role);
  if (params.accountStatus && params.accountStatus !== 'ALL') q.set('accountStatus', params.accountStatus);
  if (params.tenantId != null) q.set('tenantId', String(params.tenantId));
  if (params.sort) q.set('sort', params.sort);
  return q.toString();
}

/** Maps UI PO status filters to backend query params. */
export function poStatusQuery(statusFilter: string): Pick<ListQueryParams, 'status' | 'statuses'> {
  if (!statusFilter || statusFilter === 'ALL') return {};
  if (statusFilter === 'Shipped') return { statuses: ['Shipped', 'In Transit'] };
  if (statusFilter === 'Pending Approval') return { statuses: ['Pending Approval', 'Draft'] };
  return { status: statusFilter };
}

/** Maps procurement tab names to backend status filters. */
export function poTabQuery(tab: string): Pick<ListQueryParams, 'status' | 'statuses'> {
  switch (tab) {
    case 'pending':
      return { statuses: ['Pending Approval', 'Draft'] };
    case 'approved':
      return { status: 'Approved' };
    case 'rejected':
      return { status: 'Rejected' };
    default:
      return {};
  }
}

/** Maps delivery UI status values to backend deliveryStatus values. */
export function deliveryStatusQuery(statusFilter: string): Pick<ListQueryParams, 'status' | 'statuses'> {
  if (!statusFilter || statusFilter === 'ALL') return {};
  switch (statusFilter.toUpperCase()) {
    case 'IN_TRANSIT':
      return { status: 'In Transit' };
    case 'SHIPPED':
      return { status: 'Shipped' };
    case 'DELIVERED':
      return { status: 'Delivered' };
    case 'PENDING':
      return { status: 'Pending' };
    case 'CANCELLED':
      return { status: 'Cancelled' };
    default:
      return { status: statusFilter };
  }
}

/** Maps invoice UI status filters to backend status values. */
export function invoiceStatusQuery(statusFilter: string): Pick<ListQueryParams, 'status'> {
  if (!statusFilter || statusFilter === 'ALL') return {};
  const map: Record<string, string> = {
    PENDING: 'Pending',
    APPROVED: 'Approved',
    PAID: 'Paid',
    PARTIALLY_PAID: 'Partially Paid',
    VALIDATED: 'Validated',
    DISPUTED: 'Disputed',
    REJECTED: 'Rejected',
    AWAITING_CORRECTION: 'Awaiting Correction',
  };
  return { status: map[statusFilter.toUpperCase()] || statusFilter };
}

/** Resolve vendor IDs whose names match a search term (for PO vendor-name search). */
export function resolveVendorIdsFromSearch(
  search: string,
  vendorMap: Record<string, string>
): number[] {
  const q = search.trim().toLowerCase();
  if (!q) return [];
  return Object.entries(vendorMap)
    .filter(([, name]) => name.toLowerCase().includes(q))
    .map(([id]) => Number(id))
    .filter((id) => !Number.isNaN(id));
}

// ── Auth state helpers ────────────────────────────────────────────────────────

function getStoredState(): { token: string | null; user: any | null; tenantId: number | null } {
  if (typeof window === 'undefined') return { token: null, user: null, tenantId: null };
  try {
    const stored = sessionStorage.getItem('auth-storage');
    if (!stored) return { token: null, user: null, tenantId: null };
    const parsed = JSON.parse(stored);
    return {
      token: parsed?.state?.token ?? null,
      user: parsed?.state?.user ?? null,
      tenantId: parsed?.state?.tenantId ?? null,
    };
  } catch {
    return { token: null, user: null, tenantId: null };
  }
}

function getToken(): string | null {
  const token = getStoredState().token;
  if (!token) return null;

  const parts = token.split('.');
  if (parts.length !== 3 || parts.some((p) => !p)) {
    console.error('Invalid JWT token format - clearing authentication');
    handleAuthError();
    return null;
  }

  // Check if token is expired
  try {
    const payload = JSON.parse(atob(parts[1].replace(/-/g, '+').replace(/_/g, '/')));
    if (payload.exp && payload.exp * 1000 < Date.now()) {
      console.warn('JWT token expired - clearing authentication');
      handleAuthError();
      return null;
    }
  } catch {
    // If we can't decode the payload, let the backend validate
  }

  return token;
}

// ── Auth error handler ────────────────────────────────────────────────────────

function handleAuthError() {
  if (typeof window !== 'undefined') {
    sessionStorage.removeItem('auth-storage');
    sessionStorage.removeItem('sessionActive');
    window.location.href = '/login';
  }
}

// ── Generic fetch wrapper ─────────────────────────────────────────────────────

const FETCH_TIMEOUT_MS = 30_000; // 30 seconds

async function fetchApi<T>(
  endpoint: string,
  options: RequestInit = {}
): Promise<T> {
  const url = `${API_BASE_URL}${endpoint}`;
  const token = getToken();
  const { tenantId } = getStoredState();

  const isFormData = typeof FormData !== 'undefined' && options.body instanceof FormData;
  const headers: Record<string, string> = {
    ...(!isFormData && { 'Content-Type': 'application/json' }),
    ...((options.headers as Record<string, string>) || {}),
  };

  if (token) headers['Authorization'] = `Bearer ${token}`;

  // Forward tenantId so the API Gateway can apply tenant-level rate limiting
  // and as a fallback for services that read X-Tenant-ID from headers.
  if (tenantId) headers['X-Tenant-ID'] = String(tenantId);

  // NOTE: X-User-Id is intentionally NOT sent here.
  // The API Gateway extracts userId from the validated JWT and injects
  // X-Authenticated-User-Id as a trusted header. Any client-supplied
  // X-User-Id is stripped by the gateway to prevent spoofing.

  const controller = new AbortController();
  const timeoutId = setTimeout(() => controller.abort(), FETCH_TIMEOUT_MS);

  try {
    const response = await fetch(url, { ...options, headers, signal: controller.signal });

    if (response.status === 401) {
      handleAuthError();
      throw new Error('Session expired. Please sign in again.');
    }

    if (response.status === 403) {
      const body = await response.text().catch(() => '');
      let message = 'You do not have permission to perform this action.';
      try {
        const json = JSON.parse(body);
        if (json.message) message = json.message;
      } catch { /* keep default */ }
      console.warn('403 Forbidden — response:', body);
      throw new Error(message);
    }

    if (response.status === 500 || response.status === 502 || response.status === 503 || response.status === 504) {
      // Service is down or has an internal error — throw a clear message, not a generic crash
      throw new Error(`Service temporarily unavailable (${response.status}). Please try again later.`);
    }

    if (!response.ok) {
      const bodyText = await response.text();
      let errorMessage: string;
      try {
        const errorJson = JSON.parse(bodyText);
        errorMessage = errorJson.message || errorJson.error || JSON.stringify(errorJson);
      } catch {
        errorMessage = bodyText || `Request failed with status ${response.status}`;
      }
      throw new Error(errorMessage);
    }

    if (response.status === 204) return {} as T;

    // Some endpoints return plain text (e.g. scoring calculate)
    const contentType = response.headers.get('content-type') || '';
    if (!contentType.includes('application/json')) {
      const text = await response.text();
      return text as unknown as T;
    }

    return response.json();
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') {
      throw new Error('Request timed out. The server took too long to respond.');
    }
    if (error instanceof TypeError && error.message.includes('fetch')) {
      throw new Error('Network error. Please check your connection and try again.');
    }
    throw error;
  } finally {
    clearTimeout(timeoutId);
  }
}

async function downloadApiFile(endpoint: string, fallbackFilename: string): Promise<void> {
  const token = getToken();
  const { tenantId } = getStoredState();
  const headers: Record<string, string> = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (tenantId) headers['X-Tenant-ID'] = String(tenantId);

  const response = await fetch(`${API_BASE_URL}${endpoint}`, { headers });
  if (response.status === 401) {
    handleAuthError();
    throw new Error('Session expired. Please sign in again.');
  }
  if (!response.ok) {
    const body = await response.text().catch(() => '');
    throw new Error(body || `Download failed with status ${response.status}`);
  }

  const disposition = response.headers.get('content-disposition') || '';
  const utf8Name = disposition.match(/filename\*=UTF-8''([^;]+)/i)?.[1];
  const basicName = disposition.match(/filename="?([^";]+)"?/i)?.[1];
  const filename = utf8Name ? decodeURIComponent(utf8Name) : basicName || fallbackFilename;
  const objectUrl = URL.createObjectURL(await response.blob());
  const link = document.createElement('a');
  link.href = objectUrl;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(objectUrl);
}

// ── Auth APIs ─────────────────────────────────────────────────────────────────

export const authApi = {
  login: (email: string, password: string, tenantDomain?: string) =>
    fetchApi<{
      accessToken: string;
      tokenType: string;
      userId: number;
      email: string;
      fullName: string;
      role: string;
      procurementRole?: string;
      supplierRole?: string | null;
      tenantId: number;
      tenantName: string;
      tenantDomain: string;
      organizationType?: string;
      operatingContext?: string;
      availableContexts?: string[];
      mustChangePassword: boolean;
      permissions?: string[];
    }>('/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password, ...(tenantDomain && { tenantDomain }) }),
    }),

  register: (data: {
    fullName?: string;
    email: string;
    password: string;
    phoneNumber?: string;
    /** Optional; vendor self-reg with companyName gets default vendor-family owner role. */
    roleName?: string;
    tenantDomain?: string;
    companyName?: string;
  }) =>
    fetchApi('/auth/register', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  inviteTeamMember: (data: { fullName: string; email: string; roleName: string; phoneNumber?: string }) =>
    fetchApi<any>('/auth/invite', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  getUsers: () =>
    fetchApi<PagedResponse<any>>('/auth/users?page=0&size=500&sort=name-asc').then(unwrapPage),

  getPendingVendorApprovals: () => fetchApi<any[]>('/auth/vendor-approvals'),

  approveVendor: (userId: number) =>
    fetchApi(`/auth/vendor-approvals/${userId}/approve`, { method: 'POST' }),

  rejectVendor: (userId: number) =>
    fetchApi(`/auth/vendor-approvals/${userId}/reject`, { method: 'POST' }),

  forgotPassword: (email: string) =>
    fetchApi('/auth/forgot-password', {
      method: 'POST',
      body: JSON.stringify({ email }),
    }),

  resetPassword: (token: string, newPassword: string) =>
    fetchApi('/auth/reset-password', {
      method: 'POST',
      body: JSON.stringify({ token, newPassword }),
    }),

  getMe: () => fetchApi<any>('/auth/me'),

  changePassword: (currentPassword: string, newPassword: string) =>
    fetchApi<{ message: string }>('/auth/change-password', {
      method: 'POST',
      body: JSON.stringify({ currentPassword, newPassword }),
    }),

  getMyTenant: () => fetchApi<any>('/auth/my-tenant'),

  updateMyTenant: (name: string) =>
    fetchApi<any>('/auth/my-tenant', {
      method: 'PUT',
      body: JSON.stringify({ name }),
    }),

  logout: () => fetchApi<void>('/auth/logout', { method: 'POST' }),

  getMyTenants: () => fetchApi<{ tenantId: number; name: string; domain: string; status: string }[]>('/auth/my-tenants'),

  switchTenant: (tenantDomain: string) =>
    fetchApi<{
      accessToken: string;
      tokenType: string;
      userId: number;
      email: string;
      fullName: string;
      role: string;
      procurementRole?: string;
      supplierRole?: string | null;
      tenantId: number;
      tenantName: string;
      tenantDomain: string;
      organizationType?: string;
      operatingContext?: string;
      availableContexts?: string[];
      permissions?: string[];
    }>('/auth/switch-tenant', {
      method: 'POST',
      body: JSON.stringify({ tenantDomain }),
    }),

  switchContext: (context: 'PROCUREMENT' | 'SALES') =>
    fetchApi<{
      accessToken: string;
      tokenType: string;
      userId: number;
      email: string;
      fullName: string;
      role: string;
      procurementRole?: string;
      supplierRole?: string | null;
      tenantId: number;
      tenantName: string;
      tenantDomain: string;
      organizationType?: string;
      operatingContext?: string;
      availableContexts?: string[];
      permissions?: string[];
    }>('/auth/switch-context', {
      method: 'POST',
      body: JSON.stringify({ context }),
    }),

  // ── RBAC APIs ──────────────────────────────────────────────────────────
  getRbacCatalog: () =>
    fetchApi<{
      allPermissions: string[];
      defaultRolePermissions: Record<string, string[]>;
    }>('/auth/rbac/catalog'),

  getTenantRolesRbac: () =>
    fetchApi<{
      roles: Array<{
        roleName: string;
        permissions: string[];
        customized: boolean;
        protectedRole?: boolean;
        roleFamily?: string;
      }>;
    }>('/auth/rbac/tenant/roles'),

  createTenantRole: (roleName: string, permissions: string[], description?: string, roleFamily?: string) =>
    fetchApi<{ roleName: string; permissions: string[]; customized: boolean; protectedRole?: boolean; roleFamily?: string }>(
      '/auth/rbac/tenant/roles',
      {
        method: 'POST',
        body: JSON.stringify({ roleName, permissions, description, roleFamily }),
      }
    ),

  updateTenantRoleFamily: (roleName: string, roleFamily: string) =>
    fetchApi<{ roleName: string; permissions: string[]; customized: boolean; protectedRole?: boolean; roleFamily?: string }>(
      `/auth/rbac/tenant/roles/${encodeURIComponent(roleName)}/family`,
      {
        method: 'PUT',
        body: JSON.stringify({ roleFamily }),
      }
    ),

  updateTenantRolePermissions: (roleName: string, permissions: string[]) =>
    fetchApi<{ roleName: string; permissions: string[]; customized: boolean; protectedRole?: boolean; roleFamily?: string }>(
      `/auth/rbac/tenant/roles/${encodeURIComponent(roleName)}`,
      {
        method: 'PUT',
        body: JSON.stringify({ permissions }),
      }
    ),

  resetTenantRolePermissions: (roleName: string) =>
    fetchApi<{ roleName: string; permissions: string[]; customized: boolean; protectedRole?: boolean; roleFamily?: string }>(
      `/auth/rbac/tenant/roles/${encodeURIComponent(roleName)}/reset`,
      { method: 'POST' }
    ),

  deleteTenantRole: (roleName: string) =>
    fetchApi<{ status: string; roleName: string }>(
      `/auth/rbac/roles/${encodeURIComponent(roleName)}`,
      { method: 'DELETE' }
    ),

  /** Paginated user list with optional server-side filters (tenant-scoped). */
  getAllUsers: (params: ListQueryParams = {}) =>
    fetchApi<PagedResponse<any>>(`/auth/users?${buildListQuery(params)}`),
  getAllUsersList: () =>
    fetchApi<PagedResponse<any>>('/auth/users?page=0&size=500&sort=name-asc').then(unwrapPage),
  getUserStats: () => fetchApi<{ totalUsers: number; activeUsers: number; lockedUsers: number; tenantCount: number }>('/auth/users/stats'),
  updateUser: (userId: string, data: any) =>
    fetchApi(`/auth/users/${userId}`, {
      method: 'PUT',
      body: JSON.stringify(data),
    }),
};

// ── Procurement workflow admin APIs ─────────────────────────────────────────

export interface WorkflowStepDto {
  stepOrder?: number;
  approverRole?: string;
  triggerMinAmount?: number;
  label?: string;
  /** Optional matchers — null/undefined means "any". Step only applies when these match the document. */
  matchDepartment?: string;
  matchCategory?: string;
  matchCostCenter?: string;
}

export interface WorkflowDefinitionDto {
  id?: number;
  entityType: string;
  name?: string;
  active?: boolean;
  autoApproveBelowAmount?: number;
  /** SEQUENTIAL = multi-level chain; TIER = single highest matching step; PARALLEL = all steps must approve */
  approvalMode?: 'SEQUENTIAL' | 'TIER' | 'PARALLEL' | string;
  /** Hours after a step becomes pending before a reminder notification is sent (null/undefined = off). */
  remindAfterHours?: number;
  /** Hours after a step becomes pending before it is escalated (null/undefined = off). */
  escalateAfterHours?: number;
  /** Role notified when a pending step is escalated. */
  escalateToRole?: string;
  steps?: WorkflowStepDto[];
  states?: WorkflowStateDto[];
  transitions?: WorkflowTransitionDto[];
}

export interface WorkflowStateDto {
  stateKey: string;
  label: string;
  displayOrder?: number;
  initialState?: boolean;
  terminalState?: boolean;
}

export interface WorkflowDocumentRequirementDto {
  documentCategory: string;
  templateKey?: string;
}

export interface WorkflowTransitionDto {
  id?: number;
  fromState: string;
  toState: string;
  label: string;
  actionKey?: string;
  templateKey?: string;
  stampKey?: string;
  actionRole?: string;
  notifyRoles?: string;
  instructions?: string;
  signatureRules?: string;
  requiredDocuments?: WorkflowDocumentRequirementDto[];
}

export const workflowApi = {
  listActions: () => fetchApi<Array<{ key: string; label: string; category: string; description: string; requiresDocument: boolean }>>('/procurement/workflows/actions'),
  listDefinitions: () =>
    fetchApi<Array<WorkflowDefinitionDto>>('/procurement/workflows'),

  getContext: (entityType: string, opts?: { amount?: number; currentLevel?: number }) => {
    const p = new URLSearchParams({ entityType });
    if (opts?.amount != null) p.set('amount', String(opts.amount));
    if (opts?.currentLevel != null) p.set('currentLevel', String(opts.currentLevel));
    return fetchApi<any>(`/procurement/workflows/context?${p.toString()}`);
  },

  upsertDefinition: (definition: WorkflowDefinitionDto) =>
    fetchApi<WorkflowDefinitionDto>('/procurement/workflows', {
      method: 'PUT',
      body: JSON.stringify(definition),
    }),

  validateTransition: (request: { entityType: string; entityId: number; fromState: string; toState: string }) =>
    fetchApi<{ allowed: boolean; transitionLabel: string; missingDocumentCategories: string[] }>(
      '/procurement/workflows/transitions/validate',
      { method: 'POST', body: JSON.stringify(request) }
    ),
};

export interface OfficialDocumentTemplate { id: number; assetKey: string; name: string; language?: string; editableContent?: string; version: number; }
export interface OfficialDocumentStamp { id: number; assetKey: string; name: string; contentType?: string; version: number; }
export const officialDocumentsApi = {
  templates: () => fetchApi<OfficialDocumentTemplate[]>('/procurement/official-documents/templates'),
  saveTemplate: (template: Omit<OfficialDocumentTemplate, 'id' | 'version'>) => fetchApi<OfficialDocumentTemplate>('/procurement/official-documents/templates', { method: 'PUT', body: JSON.stringify(template) }),
  stamps: () => fetchApi<OfficialDocumentStamp[]>('/procurement/official-documents/stamps'),
  uploadStamp: async (assetKey: string, name: string, file: File) => {
    const stored = getStoredState(); const body = new FormData(); body.append('assetKey', assetKey); body.append('name', name); body.append('file', file);
    const response = await fetch(`${API_BASE_URL}/procurement/official-documents/stamps`, { method: 'POST', body, headers: stored.token ? { Authorization: `Bearer ${stored.token}` } : {} });
    if (!response.ok) throw new Error((await response.text()) || 'Could not upload stamp'); return response.json() as Promise<OfficialDocumentStamp>;
  },
  issue: (request: { templateId: number; stampId?: number; transitionId?: number; entityType: string; entityId: number; variables?: Record<string, string>; signatories?: Array<{name: string; title?: string; action?: string}> }) =>
    fetchApi<{ id: number }>('/procurement/official-documents/issue', { method: 'POST', body: JSON.stringify(request) }),
  issuedPdfUrl: (id: number) => `${API_BASE_URL}/procurement/official-documents/issued/${id}/pdf`,
};

// ── Procurement Policy APIs ───────────────────────────────────────────────────

export interface PolicyRuleDto {
  id: number;
  name: string;
  /** AMOUNT_LIMIT | CATEGORY_BLOCK | VENDOR_REQUIRED | MAVERICK_THRESHOLD */
  ruleType: 'AMOUNT_LIMIT' | 'CATEGORY_BLOCK' | 'VENDOR_REQUIRED' | 'MAVERICK_THRESHOLD' | string;
  /** BLOCK | WARN | HOLD */
  action: 'BLOCK' | 'WARN' | 'HOLD' | string;
  active: boolean;
  priority?: number;
  matchAmountMin?: number;
  matchAmountMax?: number;
  matchCategory?: string;
  matchDepartment?: string;
  matchCostCenter?: string;
  requireContract?: boolean;
  message?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface PolicyRuleRequest {
  name: string;
  ruleType: string;
  action: string;
  active?: boolean;
  priority?: number;
  matchAmountMin?: number;
  matchAmountMax?: number;
  matchCategory?: string;
  matchDepartment?: string;
  matchCostCenter?: string;
  requireContract?: boolean;
  message?: string;
}

export const policyApi = {
  list: (activeOnly = true) =>
    fetchApi<PolicyRuleDto[]>(`/procurement/policies?activeOnly=${activeOnly}`),

  create: (data: PolicyRuleRequest) =>
    fetchApi<PolicyRuleDto>('/procurement/policies', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  update: (id: string | number, data: PolicyRuleRequest) =>
    fetchApi<PolicyRuleDto>(`/procurement/policies/${id}`, {
      method: 'PUT',
      body: JSON.stringify(data),
    }),

  deactivate: (id: string | number) =>
    fetchApi<void>(`/procurement/policies/${id}/deactivate`, { method: 'POST' }),
};

// ── ERP Integration APIs (Phase 4) ────────────────────────────────────────────

export interface ErpConnectionDto {
  id?: number;
  name: string;
  baseUrl?: string;
  authType: string;
  apiKeyConfigured?: boolean;
  username?: string;
  format: string;
  deliveryMode: string;
  enabled: boolean;
  autoExportOnApprove: boolean;
  lastTestAt?: string;
  lastTestStatus?: string;
  lastTestMessage?: string;
  updatedAt?: string;
  configured?: boolean;
}

export interface ErpExportJobDto {
  id: number;
  poId: number;
  connectionId?: number;
  status: string;
  responseCode?: number;
  responseBody?: string;
  attemptCount: number;
  lastError?: string;
  idempotencyKey?: string;
  createdAt?: string;
  sentAt?: string;
}

export interface ErpTestResultDto {
  ok: boolean;
  latencyMs: number;
  message?: string;
  responseCode?: number;
}

export const erpApi = {
  getConnection: () =>
    fetchApi<ErpConnectionDto | { configured: false }>('/procurement/integrations/erp/connection'),

  upsertConnection: (data: {
    name: string;
    baseUrl?: string;
    authType?: string;
    apiKey?: string;
    username?: string;
    format?: string;
    deliveryMode?: string;
    enabled?: boolean;
    autoExportOnApprove?: boolean;
  }) =>
    fetchApi<ErpConnectionDto>('/procurement/integrations/erp/connection', {
      method: 'PUT',
      body: JSON.stringify(data),
    }),

  testConnection: () =>
    fetchApi<ErpTestResultDto>('/procurement/integrations/erp/connection/test', { method: 'POST' }),

  listExports: (poId?: number) =>
    fetchApi<ErpExportJobDto[]>(
      `/procurement/integrations/erp/exports${poId != null ? `?poId=${poId}` : ''}`
    ),

  pushPo: (poId: string | number) =>
    fetchApi<ErpExportJobDto>(`/procurement/integrations/erp/exports/po/${poId}`, { method: 'POST' }),

  latestForPo: (poId: string | number) =>
    fetchApi<ErpExportJobDto | { status: 'NONE' }>(
      `/procurement/integrations/erp/exports/po/${poId}/latest`
    ),
};

// ── External punchout supplier connection (Phase 5d) ──────────────────────────

export interface PunchoutSupplierConnectionDto {
  id?: number;
  name: string;
  supplierPunchoutUrl?: string;
  fromIdentity?: string;
  toIdentity?: string;
  sharedSecretMasked?: string;
  sharedSecretSet?: boolean;
  deliveryMode: 'STUB' | 'HTTP' | string;
  enabled: boolean;
  lastTestAt?: string;
  lastTestStatus?: string;
  lastTestMessage?: string;
  updatedAt?: string;
  configured?: boolean;
}

export const punchoutSupplierApi = {
  getConnection: () =>
    fetchApi<PunchoutSupplierConnectionDto | { configured: false }>(
      '/procurement/integrations/punchout/connection'
    ),

  upsertConnection: (data: {
    name: string;
    supplierPunchoutUrl?: string;
    fromIdentity?: string;
    toIdentity?: string;
    sharedSecret?: string;
    deliveryMode?: string;
    enabled?: boolean;
  }) =>
    fetchApi<PunchoutSupplierConnectionDto>('/procurement/integrations/punchout/connection', {
      method: 'PUT',
      body: JSON.stringify(data),
    }),

  testConnection: () =>
    fetchApi<ErpTestResultDto>('/procurement/integrations/punchout/connection/test', {
      method: 'POST',
    }),
};

// ── Procurement Attachment APIs ───────────────────────────────────────────────

export interface AttachmentDto {
  id: number;
  entityType: string;
  entityId: number;
  documentName?: string;
  originalFilename?: string;
  contentType?: string;
  uploadedBy?: number;
  uploadedAt?: string;
  sizeBytes?: number;
}

export const attachmentApi = {
  list: (entityType: string, entityId: string | number) =>
    fetchApi<AttachmentDto[]>(
      `/procurement/attachments?entityType=${encodeURIComponent(entityType)}&entityId=${entityId}`
    ),

  upload: async (
    entityType: string,
    entityId: string | number,
    file: File,
    documentName?: string
  ) => {
    const token = getToken();
    const { tenantId } = getStoredState();
    const headers: Record<string, string> = {};
    if (token) headers['Authorization'] = `Bearer ${token}`;
    if (tenantId) headers['X-Tenant-ID'] = String(tenantId);

    const form = new FormData();
    form.append('entityType', entityType);
    form.append('entityId', String(entityId));
    form.append('file', file);
    if (documentName) form.append('documentName', documentName);

    const response = await fetch(`${API_BASE_URL}/procurement/attachments`, {
      method: 'POST',
      headers,
      body: form,
    });
    if (response.status === 401) {
      handleAuthError();
      throw new Error('Session expired. Please sign in again.');
    }
    if (!response.ok) {
      const text = await response.text().catch(() => '');
      let message = text || `Upload failed (${response.status})`;
      try {
        const json = JSON.parse(text);
        message = json.message || json.error || message;
      } catch { /* keep default */ }
      throw new Error(message);
    }
    return response.json() as Promise<AttachmentDto>;
  },

  downloadUrl: (id: string | number) => `${API_BASE_URL}/procurement/attachments/${id}/file`,

  delete: (id: string | number) =>
    fetchApi<void>(`/procurement/attachments/${id}`, { method: 'DELETE' }),
};

// ── Admin APIs ────────────────────────────────────────────────────────────────

export const adminApi = {
  /** GET /api/auth/users — paginated with optional filters */
  getAllUsers: (params: ListQueryParams = {}) =>
    fetchApi<PagedResponse<any>>(`/auth/users?${buildListQuery(params)}`),
  getAllUsersList: () =>
    fetchApi<PagedResponse<any>>('/auth/users?page=0&size=500&sort=name-asc').then(unwrapPage),

  createUser: (data: {
    fullName: string;
    email: string;
    password: string;
    phoneNumber?: string;
    roleName: string;
    supplierRoleName?: string;
  }) =>
    fetchApi('/auth/admin/users', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  updateUser: (userId: string, data: any) =>
    fetchApi(`/auth/users/${userId}`, {
      method: 'PUT',
      body: JSON.stringify(data),
    }),

  deleteUser: (userId: string) =>
    fetchApi(`/admin/users/${userId}`, { method: 'DELETE' }),

  assignRole: (userId: string, roleName: string) =>
    fetchApi(`/auth/admin/users/${userId}/role`, {
      method: 'PUT',
      body: JSON.stringify({ roleName }),
    }),

  lockAccount: (userId: string) =>
    fetchApi(`/auth/admin/users/${userId}/lock`, { method: 'POST' }),

  unlockAccount: (userId: string) =>
    fetchApi(`/auth/admin/users/${userId}/unlock`, { method: 'POST' }),

  resetPassword: (userId: string, newPassword: string) =>
    fetchApi(`/auth/admin/users/${userId}/reset-password`, {
      method: 'POST',
      body: JSON.stringify({ newPassword }),
    }),
};

// ── Vendor APIs ───────────────────────────────────────────────────────────────

export const vendorApi = {
  /** Returns a PagedResponse with optional server-side search/status filters. */
  getAll: (params: ListQueryParams = {}) =>
    fetchApi<PagedResponse<any>>(`/vendors?${buildListQuery(params)}`),
  getAllList: () =>
    fetchApi<PagedResponse<any>>('/vendors?page=0&size=200').then(unwrapPage),
  getById: (id: string | number) => fetchApi<any>(`/vendors/${id}`),
  getByUserId: (userId: string | number) => fetchApi<any>(`/vendors/user/${userId}`),
  getByStatus: (status: string) => fetchApi<any[]>(`/vendors/status/${status}`),
  getCategories: () => fetchApi<any[]>('/vendors/categories'),

  /** Creates a stub vendor profile for the currently logged-in VENDOR user if one doesn't exist. */
  initProfile: (data?: { companyName?: string; email?: string }) =>
    fetchApi<any>('/vendors/init-profile', {
      method: 'POST',
      body: JSON.stringify(data || {}),
    }),

  register: (data: {
    companyName: string;
    contactPerson: string;
    email: string;
    categoryId: number;
    phoneNumber?: string;
    address?: string;
    taxId?: string;
  }) =>
    fetchApi('/vendors/register', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  update: (id: string | number, data: any) =>
    fetchApi(`/vendors/${id}`, {
      method: 'PUT',
      body: JSON.stringify(data),
    }).then((r) => { _vendorCache = null; _vendorCachePromise = null; return r; }),

  verify: (id: string | number) =>
    fetchApi(`/vendors/${id}/verify`, { method: 'POST' })
      .then((r) => { _vendorCache = null; _vendorCachePromise = null; return r; }),

  updateStatus: (id: string | number, status: string) =>
    fetchApi(`/vendors/${id}/status?status=${encodeURIComponent(status)}`, { method: 'PUT' })
      .then((r) => { _vendorCache = null; _vendorCachePromise = null; return r; }),

  getDocuments: (vendorId: string | number) =>
    fetchApi<any[]>(`/vendors/${vendorId}/documents`),

  uploadDocument: async (vendorId: string | number, formData: FormData) => {
    const token = getToken();
    const { tenantId } = getStoredState();
    const headers: Record<string, string> = {};
    if (token) headers['Authorization'] = `Bearer ${token}`;
    if (tenantId) headers['X-Tenant-ID'] = String(tenantId);
    const response = await fetch(`${API_BASE_URL}/vendors/${vendorId}/documents`, {
      method: 'POST',
      headers,
      body: formData,
    });
    if (!response.ok) {
      const text = await response.text().catch(() => 'Upload failed');
      throw new Error(text || `Upload failed (${response.status})`);
    }
    return response.json();
  },

  downloadDocumentUrl: (documentId: string | number) =>
    `${API_BASE_URL}/vendors/documents/${documentId}/file`,

  deleteDocument: (documentId: string | number) =>
    fetchApi(`/vendors/documents/${documentId}`, { method: 'DELETE' }),

  getExpiringDocuments: (date: string) =>
    fetchApi<any[]>(`/vendors/documents/expiring?date=${date}`),
};

// ── Purchase Order APIs ───────────────────────────────────────────────────────

export const poApi = {
  /** Returns a PagedResponse with optional server-side filters. */
  getAll: (params: ListQueryParams = {}) =>
    fetchApi<PagedResponse<any>>(`/purchase-orders?${buildListQuery(params)}`),
  getAllList: () =>
    fetchApi<PagedResponse<any>>('/purchase-orders?page=0&size=200').then(unwrapPage),
  getById: (id: string | number) => fetchApi<any>(`/purchase-orders/${id}`),

  /**
   * Create a PO. Provide exactly one of rfqId or contractId, plus vendorId + totalAmount.
   * expectedDeliveryDate must be a LocalDate string "YYYY-MM-DD".
   */
  create: (data: {
    rfqId?: number;
    contractId?: number;
    vendorId: number;
    totalAmount: number;
    expectedDeliveryDate?: string;
    bidId?: number;
    costCenter?: string;
    glAccount?: string;
    currency?: string;
  }) =>
    fetchApi('/purchase-orders', {
      method: 'POST',
      body: JSON.stringify(data),
      headers: { 'Idempotency-Key': crypto.randomUUID() },
    }),

  /** Update mutable fields of an existing PO. rfqId is required by the backend (@NotNull). */
  update: (id: string | number, data: {
    rfqId: number;
    vendorId: number;
    totalAmount: number;
    expectedDeliveryDate?: string;
    bidId?: number;
  }) =>
    fetchApi(`/purchase-orders/${id}`, {
      method: 'PUT',
      body: JSON.stringify(data),
    }),

  approve: (id: string | number, data?: { decision?: string; comments?: string }) =>
    fetchApi(`/purchase-orders/${id}/approve`, {
      method: 'POST',
      body: JSON.stringify(data ?? {}),
    }),

  reject: (id: string | number, data?: { comments?: string }) =>
    fetchApi(`/purchase-orders/${id}/reject`, {
      method: 'POST',
      body: JSON.stringify(data ?? {}),
    }),

  /** Vendor-side acknowledgement of an Approved PO. vendorId is only needed as a fallback. */
  acknowledge: (id: string | number, data?: { vendorId?: number }) =>
    fetchApi(`/purchase-orders/${id}/acknowledge`, {
      method: 'POST',
      body: JSON.stringify(data ?? {}),
    }),

  updateStatus: (id: string | number, status: string) =>
    fetchApi(`/purchase-orders/${id}/status?status=${encodeURIComponent(status)}`, { method: 'PUT' }),

  /** Soft-delete alias — sets status to Cancelled. */
  cancel: (id: string | number) =>
    fetchApi(`/purchase-orders/${id}/cancel`, { method: 'POST' }),

  downloadPdfUrl: (id: string | number) => `${API_BASE_URL}/purchase-orders/${id}/pdf`,

  downloadPdf: async (id: string | number, filename?: string) => {
    const token = getToken();
    const { tenantId } = getStoredState();
    const headers: Record<string, string> = {};
    if (token) headers['Authorization'] = `Bearer ${token}`;
    if (tenantId) headers['X-Tenant-ID'] = String(tenantId);
    const response = await fetch(`${API_BASE_URL}/purchase-orders/${id}/pdf`, { headers });
    if (response.status === 401) {
      handleAuthError();
      throw new Error('Session expired. Please sign in again.');
    }
    if (!response.ok) throw new Error(`PDF download failed (${response.status})`);
    const blob = await response.blob();
    const blobUrl = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = blobUrl;
    a.download = filename || `PO-${String(id).padStart(6, '0')}.pdf`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(blobUrl);
  },
};

// ── Contract APIs ─────────────────────────────────────────────────────────────

export interface ContractLineDto {
  id?: number;
  lineNumber?: number;
  itemCode?: string;
  itemName: string;
  description?: string;
  quantity: number;
  remainingQuantity?: number;
  unit?: string;
  unitPrice: number;
  baselineUnitPrice?: number;
  category?: string;
  inventoryItemId?: number;
  lineTotal?: number;
  potentialSavings?: number;
}

export interface ContractDto {
  id: number;
  contractNumber: string;
  vendorId: number;
  vendorName?: string;
  title: string;
  status: 'DRAFT' | 'ACTIVE' | 'EXPIRED' | 'CANCELLED' | string;
  startDate?: string;
  endDate?: string;
  totalValue: number;
  remainingValue: number;
  currency: string;
  costCenter?: string;
  glAccount?: string;
  sourceRfqId?: number;
  notes?: string;
  amendmentVersion?: number;
  potentialSavings?: number;
  realizedSavings?: number;
  createdBy?: number;
  createdAt?: string;
  updatedAt?: string;
  lines?: ContractLineDto[];
}

export interface ContractAmendmentDto {
  id: number;
  contractId: number;
  amendmentVersion: number;
  reason: string;
  snapshotJson?: string;
  amendedBy?: number;
  amendedAt?: string;
}

export const contractApi = {
  list: (status?: string) =>
    fetchApi<ContractDto[]>(`/procurement/contracts${status ? `?status=${encodeURIComponent(status)}` : ''}`),
  get: (id: string | number) => fetchApi<ContractDto>(`/procurement/contracts/${id}`),
  listAmendments: (id: string | number) =>
    fetchApi<ContractAmendmentDto[]>(`/procurement/contracts/${id}/amendments`),

  create: (data: {
    title: string;
    vendorId: number;
    contractNumber?: string;
    status?: string;
    startDate?: string;
    endDate?: string;
    totalValue?: number;
    currency?: string;
    costCenter?: string;
    glAccount?: string;
    sourceRfqId?: number;
    notes?: string;
    lines?: Array<{
      id?: number;
      itemCode?: string;
      itemName: string;
      description?: string;
      quantity: number;
      unit?: string;
      unitPrice: number;
      baselineUnitPrice?: number;
      category?: string;
      inventoryItemId?: number;
    }>;
  }) =>
    fetchApi<ContractDto>('/procurement/contracts', {
      method: 'POST',
      body: JSON.stringify(data),
      headers: { 'Idempotency-Key': crypto.randomUUID() },
    }),

  update: (id: string | number, data: {
    title: string;
    vendorId: number;
    status?: string;
    startDate?: string;
    endDate?: string;
    totalValue?: number;
    currency?: string;
    costCenter?: string;
    glAccount?: string;
    sourceRfqId?: number;
    notes?: string;
    lines?: Array<{
      id?: number;
      itemCode?: string;
      itemName: string;
      description?: string;
      quantity: number;
      unit?: string;
      unitPrice: number;
      baselineUnitPrice?: number;
      category?: string;
      inventoryItemId?: number;
    }>;
  }) =>
    fetchApi<ContractDto>(`/procurement/contracts/${id}`, {
      method: 'PUT',
      body: JSON.stringify(data),
    }),

  amend: (id: string | number, data: {
    reason: string;
    title?: string;
    startDate?: string;
    endDate?: string;
    totalValue?: number;
    currency?: string;
    costCenter?: string;
    glAccount?: string;
    notes?: string;
    lines?: Array<{
      id?: number;
      itemCode?: string;
      itemName: string;
      description?: string;
      quantity: number;
      unit?: string;
      unitPrice: number;
      baselineUnitPrice?: number;
      category?: string;
      inventoryItemId?: number;
    }>;
  }) =>
    fetchApi<ContractDto>(`/procurement/contracts/${id}/amend`, {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  activate: (id: string | number) =>
    fetchApi<ContractDto>(`/procurement/contracts/${id}/activate`, { method: 'POST' }),

  cancel: (id: string | number) =>
    fetchApi<ContractDto>(`/procurement/contracts/${id}/cancel`, { method: 'POST' }),
};

// ── Budget APIs ────────────────────────────────────────────────────────────────

export interface BudgetDto {
  id: number;
  name: string;
  department?: string;
  costCenter?: string;
  periodStart: string;
  periodEnd: string;
  amount: number;
  reservedAmount: number;
  committedAmount: number;
  availableAmount: number;
  currency: string;
  active: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export const budgetApi = {
  list: (activeOnly = true) =>
    fetchApi<BudgetDto[]>(`/procurement/budgets?activeOnly=${activeOnly}`),
  get: (id: string | number) => fetchApi<BudgetDto>(`/procurement/budgets/${id}`),

  create: (data: {
    name: string;
    department?: string;
    costCenter?: string;
    periodStart: string;
    periodEnd: string;
    amount: number;
    currency?: string;
    active?: boolean;
  }) =>
    fetchApi<BudgetDto>('/procurement/budgets', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  update: (id: string | number, data: {
    name: string;
    department?: string;
    costCenter?: string;
    periodStart: string;
    periodEnd: string;
    amount: number;
    currency?: string;
    active?: boolean;
  }) =>
    fetchApi<BudgetDto>(`/procurement/budgets/${id}`, {
      method: 'PUT',
      body: JSON.stringify(data),
    }),
};

// ── Change Order APIs ────────────────────────────────────────────────────────

export interface ChangeOrderDto {
  id: number;
  purchaseOrderId: number;
  poNumber?: string;
  changeNumber?: number;
  status: string;
  reason: string;
  proposedVendorId?: number;
  proposedTotalAmount?: number;
  proposedExpectedDeliveryDate?: string;
  proposedCostCenter?: string;
  proposedGlAccount?: string;
  createdBy?: number;
  createdAt?: string;
  approvedBy?: number;
  approvedAt?: string;
  appliedAt?: string;
  currentApprovalLevel?: number;
  requiredApproverRole?: string;
  workflowContext?: any;
}

export const changeOrderApi = {
  listForPo: (poId: string | number) =>
    fetchApi<ChangeOrderDto[]>(`/procurement/purchase-orders/${poId}/change-orders`),
  listPending: () => fetchApi<ChangeOrderDto[]>('/procurement/change-orders/pending'),
  get: (id: string | number) => fetchApi<ChangeOrderDto>(`/procurement/change-orders/${id}`),

  create: (poId: string | number, data: {
    reason: string;
    proposedVendorId?: number;
    proposedTotalAmount?: number;
    proposedExpectedDeliveryDate?: string;
    proposedCostCenter?: string;
    proposedGlAccount?: string;
  }) =>
    fetchApi<ChangeOrderDto>(`/procurement/purchase-orders/${poId}/change-orders`, {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  submit: (id: string | number) =>
    fetchApi<ChangeOrderDto>(`/procurement/change-orders/${id}/submit`, { method: 'POST' }),

  approve: (id: string | number) =>
    fetchApi<ChangeOrderDto>(`/procurement/change-orders/${id}/approve`, { method: 'POST' }),

  reject: (id: string | number, comments?: string) =>
    fetchApi<ChangeOrderDto>(`/procurement/change-orders/${id}/reject`, {
      method: 'POST',
      body: JSON.stringify(comments ? { comments } : {}),
    }),
};

// ── Approval Delegation APIs ──────────────────────────────────────────────────

export interface DelegationDto {
  id: number;
  delegatorUserId: number;
  delegateUserId: number;
  delegatedRole: string;
  entityType?: string;
  startsAt?: string;
  endsAt?: string;
  active: boolean;
  notes?: string;
  createdAt?: string;
}

export const delegationApi = {
  list: () => fetchApi<DelegationDto[]>('/procurement/delegations'),

  create: (data: {
    delegatorUserId: number;
    delegateUserId: number;
    delegatedRole: string;
    entityType?: string;
    startsAt?: string;
    endsAt?: string;
    notes?: string;
  }) =>
    fetchApi<DelegationDto>('/procurement/delegations', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  deactivate: (id: string | number) =>
    fetchApi<DelegationDto>(`/procurement/delegations/${id}/deactivate`, { method: 'POST' }),
};

// ── RFQ APIs ──────────────────────────────────────────────────────────────────

export const rfqApi = {
  /** Returns a PagedResponse with optional server-side filters. */
  getAll: (params: ListQueryParams = {}) =>
    fetchApi<PagedResponse<any>>(`/rfqs?${buildListQuery(params)}`),
  getAllList: () =>
    fetchApi<PagedResponse<any>>('/rfqs?page=0&size=200').then(unwrapPage),
  getById: (id: string | number) => fetchApi<any>(`/rfqs/${id}`),
  getByStatus: (status: string) => fetchApi<any[]>(`/rfqs/status/${status}`),
  /** Winning bid for an Awarded RFQ — used when creating a PO */
  getWinningBid: (rfqId: string | number) => fetchApi<any>(`/rfqs/${rfqId}/winning-bid`),

  create: (data: {
    title: string;
    description?: string;
    deadline: string;
    estimatedValue?: number;
    categoryId?: number;
    expectedQuantity?: number;
    requisitionId?: number;
    sourcingType?: 'RFQ' | 'RFI' | 'RFP' | 'AUCTION' | string;
    sealedBidding?: boolean;
  }) =>
    fetchApi('/rfqs', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  update: (id: string | number, data: any) =>
    fetchApi(`/rfqs/${id}`, {
      method: 'PUT',
      body: JSON.stringify(data),
    }),

  close: (id: string | number) =>
    fetchApi(`/rfqs/${id}/close`, { method: 'POST' }),

  /** Close current auction round and open the next (re-opens Closed auctions). */
  openNextRound: (
    id: string | number,
    data?: { closesAt?: string; sealedBidding?: boolean }
  ) =>
    fetchApi(`/rfqs/${id}/rounds`, {
      method: 'POST',
      body: JSON.stringify(data ?? {}),
    }),

  cancel: (id: string | number) =>
    fetchApi(`/rfqs/${id}/cancel`, { method: 'POST' }),
};

// ── Bid APIs ──────────────────────────────────────────────────────────────────

export const bidApi = {
  /** Response includes id, companyName, deliveryTime, score aliases */
  getByRfq: (rfqId: string | number) => fetchApi<any[]>(`/bids/rfq/${rfqId}`),
  getByVendor: (vendorId: string | number) => fetchApi<any[]>(`/bids/vendor/${vendorId}`),
  getRanked: (rfqId: string | number) => fetchApi<any[]>(`/bids/rfq/${rfqId}/ranked`),
  /** Reverse-auction leaderboard (lowest price first). */
  getRankedByPrice: (rfqId: string | number) =>
    fetchApi<any[]>(`/bids/rfq/${rfqId}/ranked-by-price`),
  getCurrentRound: (rfqId: string | number) =>
    fetchApi<any>(`/bids/rfq/${rfqId}/current-round`),

  submit: (data: {
    rfqId: number;
    vendorId: number;
    bidAmount: number;
    proposalText?: string;
    deliveryDays?: number;
  }) =>
    fetchApi('/bids', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  evaluate: (bidId: string | number) =>
    fetchApi(`/bids/${bidId}/evaluate`, { method: 'POST' }),

  award: (bidId: string | number) =>
    fetchApi(`/bids/${bidId}/award`, { method: 'POST' }),

  /** Evaluates all submitted bids for an RFQ in one call */
  evaluateAll: (rfqId: string | number) =>
    fetchApi<any[]>(`/bids/rfq/${rfqId}/evaluate-all`, { method: 'POST' }),
};

// ── Delivery APIs ─────────────────────────────────────────────────────────────

export const deliveryApi = {
  getAll: (params: ListQueryParams = {}) =>
    fetchApi<PagedResponse<any>>(`/deliveries?${buildListQuery(params)}`),
  getAllList: () =>
    fetchApi<PagedResponse<any>>('/deliveries?page=0&size=200').then(unwrapPage),
  getByPO: (poId: string | number) => fetchApi<any[]>(`/deliveries/po/${poId}`),
  getById: (id: string | number) => fetchApi<any>(`/deliveries/${id}`),

  /** Backend accepts JSON body (DeliveryRequest) */
  create: (data: {
    poId: number;
    vendorId: number;
    expectedDate?: string;
    actualDate?: string;
    quantityDelivered: number;
    quantityOrdered?: number;
    qualityRating: string;
    qualityIssueTypes?: string;
    issueNotes?: string;
    qualityRemarks?: string;
  }) =>
    fetchApi('/deliveries', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  updateStatus: (deliveryId: string | number, status: string) =>
    fetchApi(`/deliveries/${deliveryId}/status?status=${encodeURIComponent(status)}`, {
      method: 'PUT',
    }),

  listDocuments: (id: string | number) =>
    fetchApi<Array<{
      documentId: number;
      deliveryId: number;
      documentType: string;
      filename: string;
      contentType: string;
      sizeBytes: number;
      checksumSha256: string;
      uploadedBy?: number;
      uploadedAt: string;
    }>>(`/deliveries/${id}/documents`),

  uploadDocument: (id: string | number, file: File, documentType = 'SUPPORTING_DOCUMENT') => {
    const form = new FormData();
    form.append('file', file);
    form.append('documentType', documentType);
    return fetchApi(`/deliveries/${id}/documents`, { method: 'POST', body: form });
  },

  downloadDocument: (deliveryId: string | number, documentId: string | number, filename: string) =>
    downloadApiFile(`/deliveries/${deliveryId}/documents/${documentId}/file`, filename),
};

// ── Invoice APIs ──────────────────────────────────────────────────────────────

export const invoiceApi = {
  /** Paginated list with server-side search/status filters. */
  getAll: (params: ListQueryParams = {}) =>
    fetchApi<PagedResponse<any>>(`/invoices?${buildListQuery(params)}`),
  getByPO: (poId: string | number) => fetchApi<any[]>(`/invoices/po/${poId}`),
  getById: (id: string | number) => fetchApi<any>(`/invoices/${id}`),
  /** Vendor-specific endpoint — avoids N+1 of fetching per PO */
  getByVendor: (vendorId: string | number) => fetchApi<any[]>(`/invoices/vendor/${vendorId}`),

  /** Backend accepts JSON body (InvoiceRequest) */
  create: (data: {
    poId: number;
    invoiceAmount: number;
    vendorId: number;
    vendorInvoiceNumber?: string;
    dueDate?: string;
    currency?: string;
    description?: string;
    lines?: Array<{
      poLineId?: number;
      deliveryLineId?: number;
      itemCode: string;
      description?: string;
      quantity: number;
      unitPrice: number;
      lineAmount?: number;
      taxAmount?: number;
    }>;
  }) =>
    fetchApi('/invoices', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  validate: (id: string | number, expectedAmount: number, expectedQuantity: number) =>
    fetchApi(
      `/invoices/${id}/validate?expectedAmount=${expectedAmount}&expectedQuantity=${expectedQuantity}`,
      { method: 'POST' }
    ),

  dispute: (id: string | number, reason: string, evidenceDocumentIds?: number[]) => {
    const params = new URLSearchParams({ reason });
    if (evidenceDocumentIds?.length) {
      evidenceDocumentIds.forEach((docId) => params.append('evidenceDocumentIds', String(docId)));
    }
    return fetchApi(`/invoices/${id}/dispute?${params.toString()}`, { method: 'POST' });
  },

  markPaid: (id: string | number) =>
    fetchApi(`/invoices/${id}/mark-paid`, { method: 'POST' }),

  recordPayment: (
    id: string | number,
    data: { amount: number; method: string; reference?: string; notes?: string }
  ) =>
    fetchApi(`/invoices/${id}/payments`, {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  listPayments: (id: string | number) =>
    fetchApi<any[]>(`/invoices/${id}/payments`),

  getAudit: (id: string | number) => fetchApi<any[]>(`/invoices/${id}/audit`),
  getApprovalQueue: (overdueOnly = false) =>
    fetchApi<any[]>(`/invoices/approval-queue${overdueOnly ? "?overdueOnly=true" : ""}`),
  assignApproval: (id: string | number, data: { approverId: number; dueDate?: string }) =>
    fetchApi(`/invoices/${id}/assign-approval`, { method: "POST", body: JSON.stringify(data) }),
  approve: (id: string | number, comment: string) =>
    fetchApi(`/invoices/${id}/approve`, { method: "POST", body: JSON.stringify({ comment }) }),
  reject: (id: string | number, comment: string) =>
    fetchApi(`/invoices/${id}/reject`, { method: "POST", body: JSON.stringify({ comment }) }),
  listAdjustments: (id: string | number) => fetchApi<any[]>(`/invoices/${id}/adjustments`),
  createAdjustment: (id: string | number, data: { type: "CREDIT" | "DEBIT"; amount: number; reference: string; reason: string; documentId?: number }) =>
    fetchApi(`/invoices/${id}/adjustments`, { method: "POST", body: JSON.stringify(data) }),
  approveAdjustment: (invoiceId: string | number, adjustmentId: string | number) =>
    fetchApi(`/invoices/${invoiceId}/adjustments/${adjustmentId}/approve`, { method: "POST" }),
  rejectAdjustment: (invoiceId: string | number, adjustmentId: string | number) =>
    fetchApi(`/invoices/${invoiceId}/adjustments/${adjustmentId}/reject`, { method: "POST" }),
  submitCorrection: (id: string | number, data: { correctedAmount: number; vendorInvoiceNumber?: string; reason: string; documentId?: number }) =>
    fetchApi(`/invoices/${id}/corrections`, { method: "POST", body: JSON.stringify(data) }),
  listCorrections: (id: string | number) => fetchApi<any[]>(`/invoices/${id}/corrections`),
  placePaymentHold: (id: string | number, reason: string) => fetchApi(`/invoices/${id}/payment-hold`, { method: "POST", body: JSON.stringify({ reason }) }),
  releasePaymentHold: (id: string | number) => fetchApi(`/invoices/${id}/payment-hold`, { method: "DELETE" }),
  parseEInvoice: (file: File) => {
    const form = new FormData();
    form.append('file', file);
    return fetchApi<{
      detectedStandard: string;
      sourceFilename: string;
      vendorInvoiceNumber?: string;
      purchaseOrderReference?: string;
      invoiceDate?: string;
      dueDate?: string;
      currency?: string;
      invoiceAmount?: number;
      lines: Array<{
        itemCode?: string;
        description?: string;
        quantity?: number;
        unitPrice?: number;
        lineAmount?: number;
        taxAmount?: number;
      }>;
      validationWarnings: string[];
    }>('/e-invoices/parse', { method: 'POST', body: form });
  },
  listDocuments: (id: string | number) =>
    fetchApi<Array<{
      documentId: number;
      invoiceId: number;
      documentType: string;
      filename: string;
      contentType: string;
      sizeBytes: number;
      checksumSha256: string;
      uploadedBy?: number;
      uploadedAt: string;
    }>>(`/invoices/${id}/documents`),
  uploadDocument: (id: string | number, file: File, documentType = 'SUPPORTING_DOCUMENT') => {
    const form = new FormData();
    form.append('file', file);
    form.append('documentType', documentType);
    return fetchApi<{ documentId: number }>(`/invoices/${id}/documents`, { method: 'POST', body: form });
  },
  downloadDocument: (invoiceId: string | number, documentId: string | number, filename: string) =>
    downloadApiFile(`/invoices/${invoiceId}/documents/${documentId}/file`, filename),
};

export const paymentBatchApi = {
  list: (status?: string) =>
    fetchApi<any[]>(`/payment-batches${status ? `?status=${encodeURIComponent(status)}` : ""}`),
  create: (data: { invoiceIds: number[]; scheduledPaymentDate: string; notes?: string }) =>
    fetchApi<any>("/payment-batches", { method: "POST", body: JSON.stringify(data) }),
  approve: (id: string | number) =>
    fetchApi<any>(`/payment-batches/${id}/approve`, { method: "POST" }),
  execute: (id: string | number) =>
    fetchApi<any>(`/payment-batches/${id}/execute`, { method: "POST" }),
};

export const invoiceControlApi = {
  getPolicy: () => fetchApi<any>('/invoice-controls/policy'),
  updatePolicy: (data: {
    unusuallyHighAmount: number;
    similarInvoiceWindowDays: number;
    splitInvoiceWindowDays: number;
    requireSeparateSubmitterApprover: boolean;
    enforceOpenAccountingPeriod: boolean;
    defaultApproverRole?: string;
    highValueApproverRole?: string;
  }) => fetchApi<any>('/invoice-controls/policy', { method: 'PUT', body: JSON.stringify(data) }),
  listRules: () => fetchApi<any[]>('/invoice-controls/approval-rules'),
  createRule: (data: {
    name: string;
    minimumAmount?: number;
    maximumAmount?: number;
    department?: string;
    costCenter?: string;
    category?: string;
    vendorRisk?: string;
    approverUserId?: number;
    approverRole?: string;
    priority?: number;
  }) => fetchApi<any>('/invoice-controls/approval-rules', { method: 'POST', body: JSON.stringify(data) }),
  deactivateRule: (id: string | number) =>
    fetchApi<void>(`/invoice-controls/approval-rules/${id}`, { method: 'DELETE' }),
  listPeriods: () => fetchApi<any[]>('/invoice-controls/accounting-periods'),
  createPeriod: (data: { name: string; startDate: string; endDate: string; status?: string }) =>
    fetchApi<any>('/invoice-controls/accounting-periods', { method: 'POST', body: JSON.stringify(data) }),
  setPeriodStatus: (id: string | number, status: 'OPEN' | 'CLOSED' | 'LOCKED') =>
    fetchApi<any>(`/invoice-controls/accounting-periods/${id}/status?status=${status}`, { method: 'POST' }),
  listDelegations: () => fetchApi<any[]>('/invoice-controls/delegations'),
  createDelegation: (data: {
    delegatorId: number;
    delegateId: number;
    startDate: string;
    endDate: string;
    reason?: string;
  }) => fetchApi<any>('/invoice-controls/delegations', { method: 'POST', body: JSON.stringify(data) }),
  deactivateDelegation: (id: string | number) =>
    fetchApi<void>(`/invoice-controls/delegations/${id}`, { method: 'DELETE' }),
};

// ── Scoring APIs ──────────────────────────────────────────────────────────────

export const scoringApi = {
  getRanking: () => fetchApi<any[]>('/scores/ranking'),
  getByVendor: (vendorId: string | number) => fetchApi<any[]>(`/scores/vendor/${vendorId}`),
  /** Returns individual KPI breakdown + overall score + risk level */
  getPerformance: (vendorId: string | number) => fetchApi<any>(`/scores/vendor/${vendorId}/performance`),
  /** Triggers recalculation and returns the updated score */
  calculate: (vendorId: string | number) =>
    fetchApi<{ message: string; vendorId: number; overallScore?: number; riskLevel?: string }>(
      `/scores/calculate/${vendorId}`, { method: 'POST' }
    ),

  /** Recalculates scores for all vendors with prior delivery data */
  recalculateAll: () =>
    fetchApi<{ message: string; vendorsProcessed: number }>(
      `/scores/recalculate-all`, { method: 'POST' }
    ),
};
// ── Analytics APIs ────────────────────────────────────────────────────────────

export const analyticsApi = {
  getDashboard: () => fetchApi<any>('/dashboard/overview'),
  getSpendReport: () => fetchApi<any>('/reports/spend'),
  getSpendHistory: () => fetchApi<any>('/reports/spend/history'),
  getComplianceReport: () => fetchApi<any>('/reports/compliance'),

  /** userId is required by the backend */
  getActivity: (userId: string | number) =>
    fetchApi<any>(`/analytics/activity?userId=${userId}`),

  getVendorComparison: (vendorIds: (string | number)[]) =>
    fetchApi<any>(`/reports/vendor-comparison?vendorIds=${vendorIds.join(',')}`),
};

// ── Inventory APIs ────────────────────────────────────────────────────────────

export type InventoryStockStatusFilter =
  | 'ALL'
  | 'IN_STOCK'
  | 'LOW'
  | 'OUT'
  | 'OVER_MAX'
  | 'NEEDS_ATTENTION';

export type InventorySortOption =
  | 'name-asc'
  | 'name-desc'
  | 'qty-asc'
  | 'qty-desc'
  | 'sku-asc'
  | 'updated-desc';

export interface InventoryQueryParams {
  page?: number;
  size?: number;
  search?: string;
  category?: string;
  location?: string;
  stockStatus?: InventoryStockStatusFilter;
  sort?: InventorySortOption;
}

export interface InventoryStats {
  productCount: number;
  totalUnits: number;
  inStock: number;
  lowStock: number;
  outOfStock: number;
  overMax: number;
}

function buildInventoryQuery(params: InventoryQueryParams = {}): string {
  const q = new URLSearchParams();
  q.set('page', String(params.page ?? 0));
  q.set('size', String(params.size ?? 50));
  if (params.search?.trim()) q.set('search', params.search.trim());
  if (params.category && params.category !== 'ALL') q.set('category', params.category);
  if (params.location && params.location !== 'ALL') q.set('location', params.location);
  if (params.stockStatus && params.stockStatus !== 'ALL') q.set('stockStatus', params.stockStatus);
  if (params.sort) q.set('sort', params.sort);
  return q.toString();
}

export const inventoryApi = {
  getAll: (params: InventoryQueryParams = {}) =>
    fetchApi<PagedResponse<any>>(`/inventory?${buildInventoryQuery(params)}`),
  getAllList: () =>
    fetchApi<PagedResponse<any>>('/inventory?page=0&size=500&sort=name-asc').then(unwrapPage),
  getStats: () => fetchApi<InventoryStats>('/inventory/stats'),
  getFilterOptions: () =>
    fetchApi<{ categories: string[]; locations: string[] }>('/inventory/filter-options'),
  getById: (id: string | number) => fetchApi<any>(`/inventory/${id}`),

  create: (data: {
    itemCode: string;
    name: string;
    description?: string;
    quantity: number;
    minStock: number;
    maxStock: number;
    reorderPoint?: number;
    reorderQuantity?: number;
    unit?: string;
    location?: string;
    category?: string;
    barcode?: string;
    locationId?: number;
    itemType?: string;
    trackingMode?: string;
    baseUom?: string;
  }) =>
    fetchApi('/inventory', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  update: (id: string | number, data: any) =>
    fetchApi(`/inventory/${id}`, {
      method: 'PUT',
      body: JSON.stringify(data),
    }),

  delete: (id: string | number) =>
    fetchApi(`/inventory/${id}`, { method: 'DELETE' }),

  exportCsv: async () => {
    const token = getToken();
    const { tenantId } = getStoredState();
    const headers: Record<string, string> = {};
    if (token) headers['Authorization'] = `Bearer ${token}`;
    if (tenantId) headers['X-Tenant-ID'] = String(tenantId);
    const res = await fetch(`${API_BASE_URL}/inventory/export`, { headers });
    if (res.status === 401) {
      handleAuthError();
      throw new Error('Session expired. Please sign in again.');
    }
    if (!res.ok) {
      const text = await res.text().catch(() => '');
      throw new Error(text || `Export failed (${res.status})`);
    }
    return res.blob();
  },

  downloadImportTemplate: async () => {
    const token = getToken();
    const { tenantId } = getStoredState();
    const headers: Record<string, string> = {};
    if (token) headers['Authorization'] = `Bearer ${token}`;
    if (tenantId) headers['X-Tenant-ID'] = String(tenantId);
    const res = await fetch(`${API_BASE_URL}/inventory/import/template`, { headers });
    if (res.status === 401) {
      handleAuthError();
      throw new Error('Session expired. Please sign in again.');
    }
    if (!res.ok) throw new Error(`Template download failed (${res.status})`);
    return res.blob();
  },

  importCsv: async (file: File) => {
    const token = getToken();
    const { tenantId } = getStoredState();
    const headers: Record<string, string> = {};
    if (token) headers['Authorization'] = `Bearer ${token}`;
    if (tenantId) headers['X-Tenant-ID'] = String(tenantId);
    const form = new FormData();
    form.append('file', file);
    const res = await fetch(`${API_BASE_URL}/inventory/import`, {
      method: 'POST',
      headers,
      body: form,
    });
    if (res.status === 401) {
      handleAuthError();
      throw new Error('Session expired. Please sign in again.');
    }
    if (!res.ok) {
      const bodyText = await res.text();
      let message = `Import failed (${res.status})`;
      try {
        const json = JSON.parse(bodyText);
        message = json.message || json.error || message;
      } catch { /* keep */ }
      throw new Error(message);
    }
    return res.json() as Promise<{
      created: number;
      updated: number;
      skipped: number;
      errors: string[];
    }>;
  },

  adjustStock: (
    id: string | number,
    quantityChange: number,
    extra?: { reasonCode?: string; notes?: string; locationId?: number }
  ) =>
    fetchApi(`/inventory/${id}/adjust`, {
      method: 'POST',
      body: JSON.stringify({ quantityChange, ...extra }),
    }),

  listPendingAdjustments: (params: { status?: string; page?: number; size?: number } = {}) => {
    const q = new URLSearchParams();
    q.set('status', params.status || 'PENDING');
    q.set('page', String(params.page ?? 0));
    q.set('size', String(params.size ?? 50));
    return fetchApi<any>(`/inventory/adjustments/pending?${q}`);
  },

  countPendingAdjustments: () =>
    fetchApi<{ count: number }>('/inventory/adjustments/pending/count'),

  resolveAdjustment: (id: string | number, decision: 'APPROVED' | 'REJECTED', rejectionReason?: string) =>
    fetchApi(`/inventory/adjustments/pending/${id}/resolve`, {
      method: 'POST',
      body: JSON.stringify({ decision, rejectionReason }),
    }),

  getLowStock: () => fetchApi<any[]>('/inventory/low-stock'),

  getConfig: () => fetchApi<any>('/inventory/config'),
  updateConfig: (data: any) =>
    fetchApi('/inventory/config', { method: 'PUT', body: JSON.stringify(data) }),

  listLocations: (activeOnly = true) =>
    fetchApi<any[]>(`/inventory/locations${activeOnly ? '?activeOnly=true' : ''}`),
  createLocation: (data: any) =>
    fetchApi('/inventory/locations', { method: 'POST', body: JSON.stringify(data) }),

  listMovements: (params: { page?: number; size?: number; itemCode?: string } = {}) => {
    const q = new URLSearchParams();
    q.set('page', String(params.page ?? 0));
    q.set('size', String(params.size ?? 50));
    if (params.itemCode) q.set('itemCode', params.itemCode);
    return fetchApi<any>(`/inventory/movements?${q}`);
  },

  receive: (data: any) =>
    fetchApi('/inventory/receipts', { method: 'POST', body: JSON.stringify(data) }),
  issue: (data: any) =>
    fetchApi('/inventory/issues', { method: 'POST', body: JSON.stringify(data) }),

  createTransfer: (data: any) =>
    fetchApi('/inventory/transfers', { method: 'POST', body: JSON.stringify(data) }),
  listTransfers: () => fetchApi<any[]>('/inventory/transfers'),
  getTransfer: (id: string | number) => fetchApi<any>(`/inventory/transfers/${id}`),
  shipTransfer: (id: string | number) =>
    fetchApi(`/inventory/transfers/${id}/ship`, { method: 'POST' }),
  receiveTransfer: (id: string | number) =>
    fetchApi(`/inventory/transfers/${id}/receive`, { method: 'POST' }),
  cancelTransfer: (id: string | number) =>
    fetchApi(`/inventory/transfers/${id}/cancel`, { method: 'POST' }),

  listReservations: (status?: string) =>
    fetchApi<any[]>(`/inventory/reservations${status ? `?status=${status}` : ''}`),
  listOnOrder: (openOnly = true) =>
    fetchApi<any[]>(`/inventory/on-order?openOnly=${openOnly}`),
  listOnOrderLines: () => fetchApi<any[]>('/inventory/on-order/lines'),
  createReservation: (data: {
    itemId?: number;
    itemCode?: string;
    quantity: number;
    locationId?: number;
    referenceId?: number;
    notes?: string;
  }) =>
    fetchApi('/inventory/reservations', { method: 'POST', body: JSON.stringify(data) }),
  releaseReservation: (id: string | number) =>
    fetchApi(`/inventory/reservations/${id}/release`, { method: 'POST' }),

  listLots: (itemId?: number) =>
    fetchApi<any[]>(`/inventory/lots${itemId ? `?itemId=${itemId}` : ''}`),
  listExpiringLots: (withinDays = 30) =>
    fetchApi<any[]>(`/inventory/lots/expiring?withinDays=${withinDays}`),
  updateLotStatus: (id: string | number, status: string) =>
    fetchApi(`/inventory/lots/${id}/status`, { method: 'POST', body: JSON.stringify({ status }) }),
  recallLot: (lotNumber: string) =>
    fetchApi(`/inventory/lots/recall?lotNumber=${encodeURIComponent(lotNumber)}`, { method: 'POST' }),
  applyExpiryHolds: () =>
    fetchApi<{ expiredLots: number }>('/inventory/lots/apply-expiry-holds', { method: 'POST' }),
  trace: (params: { lotNumber?: string; serial?: string }) => {
    const q = new URLSearchParams();
    if (params.lotNumber) q.set('lotNumber', params.lotNumber);
    if (params.serial) q.set('serial', params.serial);
    return fetchApi<any>(`/inventory/trace?${q}`);
  },
  listSerials: (params: { itemId?: number; status?: string; locationId?: number } = {}) => {
    const q = new URLSearchParams();
    if (params.itemId != null) q.set('itemId', String(params.itemId));
    if (params.status) q.set('status', params.status);
    if (params.locationId != null) q.set('locationId', String(params.locationId));
    const qs = q.toString();
    return fetchApi<any[]>(`/inventory/serials${qs ? `?${qs}` : ''}`);
  },
  updateSerialStatus: (id: string | number, status: string) =>
    fetchApi(`/inventory/serials/${id}/status`, { method: 'POST', body: JSON.stringify({ status }) }),
  recallSerial: (serial: string) =>
    fetchApi(`/inventory/serials/recall?serial=${encodeURIComponent(serial)}`, { method: 'POST' }),

  listReasonCodes: () => fetchApi<any[]>('/inventory/reason-codes'),
  listAttributes: (entityType?: string) =>
    fetchApi<any[]>(`/inventory/attributes${entityType ? `?entityType=${entityType}` : ''}`),

  listUomConversions: (itemId?: number) =>
    fetchApi<any[]>(`/inventory/uom-conversions${itemId ? `?itemId=${itemId}` : ''}`),
  createUomConversion: (data: any) =>
    fetchApi('/inventory/uom-conversions', { method: 'POST', body: JSON.stringify(data) }),
  deleteUomConversion: (id: string | number) =>
    fetchApi(`/inventory/uom-conversions/${id}`, { method: 'DELETE' }),

  getKitBom: (kitItemId: string | number) =>
    fetchApi<any[]>(`/inventory/kits/${kitItemId}/bom`),
  replaceKitBom: (kitItemId: string | number, components: any[]) =>
    fetchApi(`/inventory/kits/${kitItemId}/bom`, {
      method: 'PUT',
      body: JSON.stringify({ kitItemId: Number(kitItemId), components }),
    }),
  assembleKit: (kitItemId: string | number, quantity: number) =>
    fetchApi(`/inventory/kits/${kitItemId}/assemble?quantity=${quantity}`, { method: 'POST' }),

  valuationReport: () => fetchApi<any>('/inventory/reports/valuation'),
  agingReport: (inactiveDays = 90) =>
    fetchApi<any>(`/inventory/reports/aging?inactiveDays=${inactiveDays}`),
  abcReport: () => fetchApi<any>('/inventory/reports/abc'),
  deadStockReport: (inactiveDays = 90) =>
    fetchApi<any>(`/inventory/reports/dead-stock?inactiveDays=${inactiveDays}`),
  reorderReport: () => fetchApi<any>('/inventory/reports/reorder'),
  generateReplenishment: () =>
    fetchApi<any[]>('/inventory/replenishment/generate', { method: 'POST' }),
  listReplenishment: (status?: string) =>
    fetchApi<any[]>(`/inventory/replenishment${status ? `?status=${status}` : ''}`),
  approveReplenishment: (id: string | number, data?: { requisitionId?: number }) =>
    fetchApi(`/inventory/replenishment/${id}/approve`, {
      method: 'POST',
      body: JSON.stringify(data || {}),
    }),
  linkReplenishmentRequisition: (id: string | number, requisitionId: number) =>
    fetchApi(`/inventory/replenishment/${id}/link-requisition`, {
      method: 'POST',
      body: JSON.stringify({ requisitionId }),
    }),
  dismissReplenishment: (id: string | number) =>
    fetchApi(`/inventory/replenishment/${id}/dismiss`, { method: 'POST' }),

  listReturns: () => fetchApi<any[]>('/inventory/returns'),
  createReturn: (data: any) =>
    fetchApi('/inventory/returns', { method: 'POST', body: JSON.stringify(data) }),
  receiveReturn: (id: string | number) =>
    fetchApi(`/inventory/returns/${id}/receive`, { method: 'POST' }),
  cancelReturn: (id: string | number) =>
    fetchApi(`/inventory/returns/${id}/cancel`, { method: 'POST' }),

  getItemAttributes: (itemId: string | number) =>
    fetchApi<Record<string, unknown>>(`/inventory/items/${itemId}/attributes`),
  setItemAttributes: (itemId: string | number, attributes: Record<string, unknown>) =>
    fetchApi(`/inventory/items/${itemId}/attributes`, {
      method: 'PUT',
      body: JSON.stringify({ attributes }),
    }),
  createAttribute: (data: any) =>
    fetchApi('/inventory/attributes', { method: 'POST', body: JSON.stringify(data) }),
  deleteAttribute: (id: string | number) =>
    fetchApi(`/inventory/attributes/${id}`, { method: 'DELETE' }),

  putawaySuggestion: (itemCode: string) =>
    fetchApi<any>(`/inventory/warehouse/putaway-suggestion?itemCode=${encodeURIComponent(itemCode)}`),
  listWaves: () => fetchApi<any[]>('/inventory/warehouse/waves'),
  createWave: (data: any) =>
    fetchApi('/inventory/warehouse/waves', { method: 'POST', body: JSON.stringify(data) }),
  waveLines: (id: string | number) =>
    fetchApi<any[]>(`/inventory/warehouse/waves/${id}/lines`),
  executeWave: (id: string | number) =>
    fetchApi(`/inventory/warehouse/waves/${id}/execute`, { method: 'POST' }),
  cancelWave: (id: string | number) =>
    fetchApi(`/inventory/warehouse/waves/${id}/cancel`, { method: 'POST' }),
  packFromWave: (id: string | number) =>
    fetchApi(`/inventory/warehouse/waves/${id}/pack`, { method: 'POST' }),
  listPacks: () => fetchApi<any[]>('/inventory/warehouse/packs'),
  packLines: (id: string | number) =>
    fetchApi<any[]>(`/inventory/warehouse/packs/${id}/lines`),
  confirmPackLine: (id: string | number, data: { lineId?: number; itemCode?: string; barcode?: string; quantity?: number }) =>
    fetchApi(`/inventory/warehouse/packs/${id}/lines/confirm`, { method: 'POST', body: JSON.stringify(data) }),
  markPacked: (id: string | number) =>
    fetchApi(`/inventory/warehouse/packs/${id}/pack`, { method: 'POST' }),
  shipPack: (id: string | number, data?: { carrierCode?: string; trackingNumber?: string; handlingUnitId?: number; fromLocationId?: number }) =>
    fetchApi(`/inventory/warehouse/packs/${id}/ship`, {
      method: 'POST',
      body: JSON.stringify(data || {}),
    }),

  listWarehouseTasks: (params: { status?: string; assignedTo?: number } = {}) => {
    const q = new URLSearchParams();
    if (params.status) q.set('status', params.status);
    if (params.assignedTo != null) q.set('assignedTo', String(params.assignedTo));
    const qs = q.toString();
    return fetchApi<any[]>(`/inventory/warehouse/tasks${qs ? `?${qs}` : ''}`);
  },
  createWarehouseTask: (data: any) =>
    fetchApi('/inventory/warehouse/tasks', { method: 'POST', body: JSON.stringify(data) }),
  createWaveTasks: (waveId: string | number) =>
    fetchApi(`/inventory/warehouse/waves/${waveId}/tasks`, { method: 'POST' }),
  assignWarehouseTask: (id: string | number) =>
    fetchApi(`/inventory/warehouse/tasks/${id}/assign`, { method: 'POST' }),
  startWarehouseTask: (id: string | number) =>
    fetchApi(`/inventory/warehouse/tasks/${id}/start`, { method: 'POST' }),
  completeWarehouseTask: (id: string | number) =>
    fetchApi(`/inventory/warehouse/tasks/${id}/complete`, { method: 'POST' }),
  cancelWarehouseTask: (id: string | number) =>
    fetchApi(`/inventory/warehouse/tasks/${id}/cancel`, { method: 'POST' }),

  listHandlingUnits: () => fetchApi<any[]>('/inventory/warehouse/handling-units'),
  createHandlingUnit: (data: any) =>
    fetchApi('/inventory/warehouse/handling-units', { method: 'POST', body: JSON.stringify(data) }),
  attachHuToPack: (huId: string | number, packId: string | number) =>
    fetchApi(`/inventory/warehouse/handling-units/${huId}/attach-pack?packId=${packId}`, { method: 'POST' }),
  rfScan: (data: any) =>
    fetchApi('/inventory/warehouse/rf/scan', { method: 'POST', body: JSON.stringify(data) }),

  listOutbox: (status = 'FAILED') =>
    fetchApi<any[]>(`/inventory/outbox?status=${encodeURIComponent(status)}`),
  outboxCounts: () => fetchApi<Record<string, number>>('/inventory/outbox/counts'),
  retryOutbox: (id: string | number) =>
    fetchApi(`/inventory/outbox/${id}/retry`, { method: 'POST' }),

  getLocationAttributes: (locationId: string | number) =>
    fetchApi<Record<string, unknown>>(`/inventory/locations/${locationId}/attributes`),
  setLocationAttributes: (locationId: string | number, attributes: Record<string, unknown>) =>
    fetchApi(`/inventory/locations/${locationId}/attributes`, {
      method: 'PUT',
      body: JSON.stringify({ attributes }),
    }),

  listCycleCounts: () => fetchApi<any[]>('/inventory/cycle-counts'),
  createCycleCount: (data: any) =>
    fetchApi('/inventory/cycle-counts', { method: 'POST', body: JSON.stringify(data) }),
  getCycleCountLines: (id: string | number) =>
    fetchApi<any[]>(`/inventory/cycle-counts/${id}/lines`),
  submitCycleCount: (id: string | number, data: any) =>
    fetchApi(`/inventory/cycle-counts/${id}/submit`, { method: 'POST', body: JSON.stringify(data) }),
  postCycleCount: (id: string | number) =>
    fetchApi(`/inventory/cycle-counts/${id}/post`, { method: 'POST' }),

  createReasonCode: (data: any) =>
    fetchApi('/inventory/reason-codes', { method: 'POST', body: JSON.stringify(data) }),
  deleteReasonCode: (id: string | number) =>
    fetchApi(`/inventory/reason-codes/${id}`, { method: 'DELETE' }),

  updateLocation: (id: string | number, data: any) =>
    fetchApi(`/inventory/locations/${id}`, { method: 'PUT', body: JSON.stringify(data) }),
  deactivateLocation: (id: string | number) =>
    fetchApi(`/inventory/locations/${id}`, { method: 'DELETE' }),

  warehouseReceive: (data: any) =>
    fetchApi('/inventory/warehouse/receive', { method: 'POST', body: JSON.stringify(data) }),
  warehousePutaway: (data: any) =>
    fetchApi('/inventory/warehouse/putaway', { method: 'POST', body: JSON.stringify(data) }),
  warehousePick: (data: any) =>
    fetchApi('/inventory/warehouse/pick', { method: 'POST', body: JSON.stringify(data) }),
  barcodeLookup: (barcode: string) =>
    fetchApi<any>(`/inventory/warehouse/lookup/${encodeURIComponent(barcode)}`),
  itemPositions: (itemId: string | number) =>
    fetchApi<any[]>(`/inventory/items/${itemId}/positions`),
  locationPositions: (locationId: string | number) =>
    fetchApi<any[]>(`/inventory/locations/${locationId}/positions`),
};

// ── Settings APIs ─────────────────────────────────────────────────────────────

export const settingsApi = {
  getSettings: () => fetchApi<any>('/auth/settings'),
  updateSettings: (data: any) =>
    fetchApi('/auth/settings', { method: 'PUT', body: JSON.stringify(data) }),

  getNotifications: () => fetchApi<any>('/auth/settings/notifications'),
  updateNotifications: (data: any) =>
    fetchApi('/auth/settings/notifications', { method: 'PUT', body: JSON.stringify(data) }),

  getSecurity: () => fetchApi<any>('/auth/settings/security'),
  updateSecurity: (data: any) =>
    fetchApi('/auth/settings/security', { method: 'PUT', body: JSON.stringify(data) }),
};

// ── Punchout / hosted catalog APIs (Phase 4c) ─────────────────────────────────

export const punchoutApi = {
  setup: (data?: {
    department?: string;
    costCenter?: string;
    glAccount?: string;
    currency?: string;
    returnUrl?: string;
    buyerCookie?: string;
    mode?: 'HOSTED' | 'EXTERNAL' | string;
    connectionId?: number;
  }) =>
    fetchApi<{
      sessionId: number;
      sessionToken: string;
      punchoutUrl: string;
      expiresAt: string;
      mode?: string;
      supplierPunchoutUrl?: string;
      setupCxml?: string;
      stub?: boolean;
      browserFormPostUrl?: string;
    }>('/procurement/punchout/setup', {
      method: 'POST',
      body: JSON.stringify(data || {}),
    }),

  getSession: (id: string | number) =>
    fetchApi<any>(`/procurement/punchout/sessions/${id}`),

  /** Public — EXTERNAL launch payload (Form POST / stub). */
  getLaunch: (sessionToken: string) =>
    fetchApi<{
      sessionToken: string;
      mode: string;
      stub: boolean;
      supplierPunchoutUrl?: string;
      setupCxml?: string;
      browserFormPostUrl?: string;
      returnUrl?: string;
    }>(`/procurement/punchout/site/${encodeURIComponent(sessionToken)}/launch`),

  /** Public — no JWT required (session token in path). */
  getCatalog: (sessionToken: string) =>
    fetchApi<{ sessionToken: string; catalog: Array<{
      supplierPartId: string;
      name: string;
      description?: string;
      unit?: string;
      unitPrice: number;
      currency?: string;
      category?: string;
      inventoryItemId?: number;
    }> }>(`/procurement/punchout/site/${encodeURIComponent(sessionToken)}`),

  saveCart: (sessionToken: string, lines: Array<{
    supplierPartId?: string;
    itemName?: string;
    description?: string;
    quantity: number;
    unit?: string;
    unitPrice?: number;
    inventoryItemId?: number;
    category?: string;
  }>) =>
    fetchApi<any[]>(`/procurement/punchout/site/${encodeURIComponent(sessionToken)}/cart`, {
      method: 'POST',
      body: JSON.stringify(lines),
    }),

  orderMessage: (data: {
    sessionToken: string;
    buyerCookie?: string;
    currency?: string;
    lines: Array<{
      supplierPartId?: string;
      itemName?: string;
      description?: string;
      quantity: number;
      unit?: string;
      unitPrice?: number;
      inventoryItemId?: number;
      category?: string;
    }>;
  }) =>
    fetchApi<{
      sessionId: number;
      requisitionId: number;
      requisitionNumber: string;
      redirectUrl: string;
      status: string;
    }>('/procurement/punchout/orderMessage', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  /** Public — POST raw PunchOutOrderMessage cXML. */
  orderMessageCxml: async (xml: string) => {
    const res = await fetch('/api/procurement/punchout/cxml/orderMessage', {
      method: 'POST',
      headers: { 'Content-Type': 'application/xml' },
      body: xml,
    });
    if (!res.ok) {
      const text = await res.text();
      throw new Error(text || `cXML order message failed (${res.status})`);
    }
    return res.json() as Promise<{
      sessionId: number;
      requisitionId: number;
      requisitionNumber: string;
      redirectUrl: string;
      status: string;
    }>;
  },
};

// ── Requisition APIs ──────────────────────────────────────────────────────────

export const requisitionApi = {
  getAll: (params: ListQueryParams = {}) =>
    fetchApi<PagedResponse<any>>(`/procurement/requisitions?${buildListQuery(params)}`),
  getAllList: () =>
    fetchApi<PagedResponse<any>>('/procurement/requisitions?page=0&size=200').then(unwrapPage),
  getById: (id: string | number) => fetchApi<any>(`/procurement/requisitions/${id}`),

  create: (data: {
    department: string;
    justification?: string;
    estimatedBudget: number;
    costCenter?: string;
    glAccount?: string;
    currency?: string;
    items: Array<{
      itemName: string;
      itemCode?: string;
      description?: string;
      quantity: number;
      unit?: string;
      estimatedUnitPrice: number;
      category?: string;
      inventoryItemId?: number;
    }>;
  }) =>
    fetchApi('/procurement/requisitions', {
      method: 'POST',
      body: JSON.stringify(data),
      headers: { 'Idempotency-Key': crypto.randomUUID() },
    }),

  submit: (id: string | number) =>
    fetchApi(`/procurement/requisitions/${id}/submit`, { method: 'POST' }),

  update: (id: string | number, data: {
    department: string;
    justification?: string;
    estimatedBudget: number;
    costCenter?: string;
    glAccount?: string;
    currency?: string;
    items: Array<{
      itemName: string;
      itemCode?: string;
      description?: string;
      quantity: number;
      unit?: string;
      estimatedUnitPrice: number;
      category?: string;
      inventoryItemId?: number;
    }>;
  }) =>
    fetchApi(`/procurement/requisitions/${id}`, {
      method: 'PUT',
      body: JSON.stringify(data),
    }),

  cancel: (id: string | number, data?: { comments?: string }) =>
    fetchApi(`/procurement/requisitions/${id}/cancel`, {
      method: 'POST',
      body: JSON.stringify(data ?? {}),
    }),

  getMyRequisitions: () => fetchApi<any[]>('/procurement/requisitions/my-requisitions'),
  getByStatus: (status: string) =>
    fetchApi<any[]>(`/procurement/requisitions/status/${status}`),

  approve: (id: string | number, data: { decision: string; comments?: string }) =>
    fetchApi(`/procurement/requisitions/${id}/approve`, {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  split: (
    id: string | number,
    data: { items: Array<{ itemId: number; quantity: number }>; rfqId?: number }
  ) =>
    fetchApi<any>(`/procurement/requisitions/${id}/split`, {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  linkAllocationsToRfq: (
    id: string | number,
    data: { rfqId: number; allocationIds?: number[] }
  ) =>
    fetchApi<any[]>(`/procurement/requisitions/${id}/allocations/link-rfq`, {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  listAllocations: (id: string | number) =>
    fetchApi<any[]>(`/procurement/requisitions/${id}/allocations`),
};

export const matchToleranceApi = {
  get: () =>
    fetchApi<{
      tenantId?: number;
      quantityTolerancePercent?: number;
      priceTolerancePercent?: number;
      amountTolerancePercent?: number;
    }>('/settings/match-tolerance'),
  upsert: (data: {
    quantityTolerancePercent?: number;
    priceTolerancePercent?: number;
    amountTolerancePercent?: number;
  }) =>
    fetchApi('/settings/match-tolerance', {
      method: 'PUT',
      body: JSON.stringify(data),
    }),
};

// ── 3-Way Match APIs ──────────────────────────────────────────────────────────

export const threeWayMatchApi = {
  /** Backend now accepts JSON body (ThreeWayMatchRequest) */
  validate: (
    poId: number,
    deliveryId: number,
    invoiceId: number,
    poAmount: number,
    poQuantity: number
  ): Promise<{ status: string; mismatchReason?: string }> =>
    fetchApi('/threewaymatch/validate', {
      method: 'POST',
      body: JSON.stringify({ poId, deliveryId, invoiceId, poAmount, poQuantity }),
    }),

  getByPO: (poId: string | number) => fetchApi<any>(`/threewaymatch/po/${poId}`),
};

// ── Dispute APIs ──────────────────────────────────────────────────────────────

export const disputeApi = {
  raise: (data: {
    poId: number;
    deliveryId?: number;
    invoiceId?: number;
    disputeType: string;
    description: string;
    evidenceDocumentIds?: number[];
  }) =>
    fetchApi('/disputes', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  getAll: () =>
    fetchApi<PagedResponse<any> | any[]>('/disputes?page=0&size=200').then(unwrapPage),
  getById: (id: string | number) => fetchApi<any>(`/disputes/${id}`),

  resolve: (id: string | number, data: { resolution: string; outcome: "APPROVE_INVOICE" | "REJECT_INVOICE" | "REQUEST_CORRECTION" }) =>
    fetchApi(`/disputes/${id}/resolve`, {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  getByStatus: (status: string) => fetchApi<any[]>(`/disputes/status/${status}`),
};

// ── Vendor name lookup cache ──────────────────────────────────────────────────

let _vendorCache: Map<string, string> | null = null;
let _vendorCachePromise: Promise<Map<string, string>> | null = null;

/** Call after any vendor create/update/status change to force a fresh fetch on next use. */
export function invalidateVendorCache() {
  _vendorCache = null;
  _vendorCachePromise = null;
}

/** Returns a Map<vendorId, companyName> fetched once per page load.
 * Subsequent calls return the cached map immediately.
 */
export async function getCompanyNameMap(): Promise<Map<string, string>> {
  if (_vendorCache) return _vendorCache;
  if (_vendorCachePromise) return _vendorCachePromise;

  _vendorCachePromise = vendorApi.getAllList()
    .then((vendors: any[]) => {
      const map = new Map<string, string>();
      vendors.forEach((v: any) => {
        const id = String(v.vendorId || v.id || '');
        const name = v.companyName || v.name || '';
        if (id && name) map.set(id, name);
      });
      if (map.size > 0) _vendorCache = map;
      else _vendorCachePromise = null;
      return map;
    })
    .catch(() => {
      _vendorCachePromise = null; // allow retry on next call
      return new Map<string, string>();
    });

  return _vendorCachePromise;
}

// ── Category name lookup cache ────────────────────────────────────────────────

let _categoryCache: Map<string, string> | null = null;
let _categoryCachePromise: Promise<Map<string, string>> | null = null;

/**
 * Returns a Map<categoryId, categoryName> fetched once per page load.
 * Used to resolve category IDs to human-readable names on the frontend.
 */
export async function getCategoryNameMap(): Promise<Map<string, string>> {
  if (_categoryCache) return _categoryCache;
  if (_categoryCachePromise) return _categoryCachePromise;

  _categoryCachePromise = vendorApi.getCategories()
    .then((categories: any[]) => {
      const map = new Map<string, string>();
      categories.forEach((c: any) => {
        const id = String(c.categoryId || c.id || '');
        const name = c.categoryName || c.name || '';
        if (id && name) map.set(id, name);
      });
      if (map.size > 0) _categoryCache = map;
      else _categoryCachePromise = null;
      return map;
    })
    .catch(() => {
      _categoryCachePromise = null;
      return new Map<string, string>();
    });

  return _categoryCachePromise;
}

/** Resolves a vendor name from the cache. Falls back to the provided fallback string. */
export function resolvecompanyName(
  vendorId: string | number | undefined | null,
  fallback = 'Unknown vendor'
): string {
  if (!vendorId) return '—';
  const id = String(vendorId);
  return _vendorCache?.get(id) ?? fallback;
}

/** Alias kept for backward compatibility — prefer getCompanyNameMap for new code. */
export const getVendorNameMap = getCompanyNameMap;

// ── User name lookup cache ────────────────────────────────────────────────────

let _userCache: Map<string, string> | null = null;
let _userCachePromise: Promise<Map<string, string>> | null = null;

export function invalidateUserCache() {
  _userCache = null;
  _userCachePromise = null;
}

/** Returns a Map<userId, displayName> (fullName or email). */
export async function getUserNameMap(): Promise<Map<string, string>> {
  if (_userCache) return _userCache;
  if (_userCachePromise) return _userCachePromise;

  _userCachePromise = authApi.getAllUsersList()
    .then((users: any[]) => {
      const map = new Map<string, string>();
      (users ?? []).forEach((u: any) => {
        const id = String(u.userId || u.id || '');
        const name = u.fullName || u.email || '';
        if (id && name) map.set(id, name);
      });
      if (map.size > 0) _userCache = map;
      else _userCachePromise = null;
      return map;
    })
    .catch(() => {
      _userCachePromise = null;
      return new Map<string, string>();
    });

  return _userCachePromise;
}

// ── Audit Log APIs ────────────────────────────────────────────────────────────

export const auditApi = {
  getAll: (params?: { actionType?: string; entityAffected?: string; q?: string }) => {
    const q = new URLSearchParams();
    if (params?.actionType?.trim()) q.set('actionType', params.actionType.trim());
    if (params?.entityAffected?.trim()) q.set('entityAffected', params.entityAffected.trim());
    if (params?.q?.trim()) q.set('q', params.q.trim());
    const qs = q.toString();
    return fetchApi<any[]>(`/auth/audit-logs${qs ? `?${qs}` : ''}`);
  },
};

// ── Notification APIs ─────────────────────────────────────────────────────────

export const notificationApi = {
  getUserNotifications: (userId: string | number) =>
    fetchApi<any[]>(`/notifications/user/${userId}`),

  getUnread: (userId: string | number) =>
    fetchApi<any[]>(`/notifications/user/${userId}/unread`),

  markAsRead: (id: string | number) =>
    fetchApi(`/notifications/${id}/read`, { method: 'POST' }),

  create: (data: any) =>
    fetchApi('/notifications', { method: 'POST', body: JSON.stringify(data) }),
};

// ── Super Admin APIs ──────────────────────────────────────────────────────────

export interface TenantResponse {
  tenantId: number;
  name: string;
  domain: string;
  status: 'ACTIVE' | 'SUSPENDED' | 'INACTIVE';
  subscriptionPlan: 'BASIC' | 'PROFESSIONAL' | 'ENTERPRISE';
  settings?: Record<string, any>;
  createdAt?: string;
  updatedAt?: string;
  userCount: number;
}

export interface TenantRequest {
  name: string;
  domain: string;
  status: 'ACTIVE' | 'SUSPENDED' | 'INACTIVE';
  subscriptionPlan: 'BASIC' | 'PROFESSIONAL' | 'ENTERPRISE';
  settings?: Record<string, any>;
}

export interface SystemOverview {
  totalTenants: number;
  activeTenants: number;
  suspendedTenants: number;
  totalUsers: number;
}

export interface SuperAdminUser {
  userId: number;
  fullName: string;
  email: string;
  phoneNumber?: string;
  roleName: string;
  active: boolean;
  accountLocked: boolean;
  lastLogin?: string;
  registrationDate?: string;
  tenantId?: number;
  tenantName?: string;
}

export interface TenantStats {
  totalTenants: number;
  activeTenants: number;
  suspendedTenants: number;
  totalUsers: number;
}

export interface UserStats {
  totalUsers: number;
  activeUsers: number;
  lockedUsers: number;
  tenantCount: number;
}

export const superAdminApi = {
  // Tenants
  getAllTenants: (params: ListQueryParams = {}) =>
    fetchApi<PagedResponse<TenantResponse>>(`/super-admin/tenants?${buildListQuery(params)}`),
  getAllTenantsList: () =>
    fetchApi<PagedResponse<TenantResponse>>('/super-admin/tenants?page=0&size=500&sort=name-asc').then(unwrapPage),
  getTenantStats: () => fetchApi<TenantStats>('/super-admin/tenants/stats'),
  createTenant: (data: TenantRequest) =>
    fetchApi<TenantResponse>('/super-admin/tenants', { method: 'POST', body: JSON.stringify(data) }),
  updateTenant: (id: number, data: TenantRequest) =>
    fetchApi<TenantResponse>(`/super-admin/tenants/${id}`, { method: 'PUT', body: JSON.stringify(data) }),
  suspendTenant: (id: number) =>
    fetchApi<TenantResponse>(`/super-admin/tenants/${id}/suspend`, { method: 'POST' }),
  activateTenant: (id: number) =>
    fetchApi<TenantResponse>(`/super-admin/tenants/${id}/activate`, { method: 'POST' }),
  deleteTenant: (id: number) =>
    fetchApi<void>(`/super-admin/tenants/${id}`, { method: 'DELETE' }),
  // Cross-tenant users
  getAllUsers: (params: ListQueryParams = {}) =>
    fetchApi<PagedResponse<SuperAdminUser>>(`/super-admin/users?${buildListQuery(params)}`),
  getAllUsersList: () =>
    fetchApi<PagedResponse<SuperAdminUser>>('/super-admin/users?page=0&size=500&sort=name-asc').then(unwrapPage),
  getUserStats: () => fetchApi<UserStats>('/super-admin/users/stats'),
  createUser: (data: {
    fullName: string; email: string; password: string;
    phoneNumber?: string; roleName: string; supplierRoleName?: string; tenantId: number;
  }) => fetchApi('/super-admin/users', { method: 'POST', body: JSON.stringify(data) }),
  assignRole: (userId: number, roleName: string) =>
    fetchApi(`/super-admin/users/${userId}/role`, { method: 'PUT', body: JSON.stringify({ roleName }) }),
  lockUser: (userId: number) =>
    fetchApi(`/super-admin/users/${userId}/lock`, { method: 'POST' }),
  unlockUser: (userId: number) =>
    fetchApi(`/super-admin/users/${userId}/unlock`, { method: 'POST' }),
  resetPassword: (userId: number, newPassword: string) =>
    fetchApi(`/super-admin/users/${userId}/reset-password`, { method: 'POST', body: JSON.stringify({ newPassword }) }),
  deleteUser: (userId: number) =>
    fetchApi<void>(`/super-admin/users/${userId}`, { method: 'DELETE' }),
  // Overview
  getOverview: () => fetchApi<SystemOverview>('/super-admin/overview'),
};
