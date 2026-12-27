"use client";

import { useEffect, useState } from "react";
import { erpApi, type ErpConnectionDto, type ErpExportJobDto } from "@/lib/api";
import { useAuthStore } from "@/lib/auth-store";
import { useToast } from "@/hooks/use-toast";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Loader2, Plug, Save, Send } from "lucide-react";

const EMPTY: ErpConnectionDto = {
  name: "Default ERP",
  baseUrl: "",
  authType: "NONE",
  format: "JSON",
  deliveryMode: "STUB",
  enabled: false,
  autoExportOnApprove: true,
};

export function ErpSettingsPanel() {
  const { toast } = useToast();
  const hasPermission = useAuthStore((s) => s.hasPermission);
  const canManage =
    hasPermission("integrations:manage") || hasPermission("settings:update");

  const [form, setForm] = useState<ErpConnectionDto>(EMPTY);
  const [apiKey, setApiKey] = useState("");
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [testing, setTesting] = useState(false);
  const [recent, setRecent] = useState<ErpExportJobDto[]>([]);

  const load = async () => {
    try {
      setLoading(true);
      const [conn, jobs] = await Promise.all([
        erpApi.getConnection(),
        erpApi.listExports().catch(() => [] as ErpExportJobDto[]),
      ]);
      if (conn && "configured" in conn && conn.configured === false) {
        setForm(EMPTY);
      } else if (conn && "name" in conn) {
        setForm({ ...EMPTY, ...conn });
      }
      setRecent((jobs || []).slice(0, 8));
    } catch (err) {
      toast({
        title: "Could not load ERP settings",
        description: err instanceof Error ? err.message : "Failed",
        variant: "destructive",
      });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  async function handleSave(e: React.FormEvent) {
    e.preventDefault();
    if (!canManage) return;
    setSaving(true);
    try {
      const saved = await erpApi.upsertConnection({
        name: form.name,
        baseUrl: form.baseUrl || undefined,
        authType: form.authType,
        apiKey: apiKey || undefined,
        username: form.username || undefined,
        format: form.format,
        deliveryMode: form.deliveryMode,
        enabled: form.enabled,
        autoExportOnApprove: form.autoExportOnApprove,
      });
      setForm({ ...EMPTY, ...saved });
      setApiKey("");
      toast({ title: "ERP connection saved" });
    } catch (err) {
      toast({
        title: "Save failed",
        description: err instanceof Error ? err.message : "Could not save",
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  }

  async function handleTest() {
    if (!canManage) return;
    setTesting(true);
    try {
      const result = await erpApi.testConnection();
      toast({
        title: result.ok ? "Connection OK" : "Connection failed",
        description: `${result.message || ""} (${result.latencyMs}ms)`,
        variant: result.ok ? "default" : "destructive",
      });
      await load();
    } catch (err) {
      toast({
        title: "Test failed",
        description: err instanceof Error ? err.message : "Could not test",
        variant: "destructive",
      });
    } finally {
      setTesting(false);
    }
  }

  if (loading) {
    return (
      <div className="flex justify-center py-10">
        <Loader2 className="h-5 w-5 animate-spin text-gray-400" />
      </div>
    );
  }

  return (
    <div className="space-y-3">
      <div className="border border-gray-200 rounded overflow-hidden">
        <div className="flex items-center px-4 py-3 border-b border-gray-100 gap-2">
          <Plug className="h-4 w-4 text-gray-500" />
          <div>
            <p className="text-xs font-medium text-gray-700">ERP connector</p>
            <p className="text-[11px] text-gray-500">
              Export approved purchase orders as JSON/CSV via Kafka topic{" "}
              <code className="text-[10px]">erp.po.export</code>
            </p>
          </div>
        </div>

        <form onSubmit={handleSave} className="p-4 space-y-3">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            <div className="space-y-1.5">
              <Label className="text-xs">Name</Label>
              <Input
                className="h-8 text-xs"
                value={form.name}
                disabled={!canManage}
                onChange={(e) => setForm({ ...form, name: e.target.value })}
                required
              />
            </div>
            <div className="space-y-1.5">
              <Label className="text-xs">Delivery mode</Label>
              <Select
                value={form.deliveryMode}
                disabled={!canManage}
                onValueChange={(v) => setForm({ ...form, deliveryMode: v })}
              >
                <SelectTrigger className="h-8 text-xs">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="STUB">Stub (log & mark sent)</SelectItem>
                  <SelectItem value="HTTP">HTTP POST</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1.5 md:col-span-2">
              <Label className="text-xs">Endpoint URL</Label>
              <Input
                className="h-8 text-xs"
                placeholder="https://erp.example.com/api/purchase-orders"
                value={form.baseUrl || ""}
                disabled={!canManage}
                onChange={(e) => setForm({ ...form, baseUrl: e.target.value })}
              />
            </div>
            <div className="space-y-1.5">
              <Label className="text-xs">Auth type</Label>
              <Select
                value={form.authType}
                disabled={!canManage}
                onValueChange={(v) => setForm({ ...form, authType: v })}
              >
                <SelectTrigger className="h-8 text-xs">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="NONE">None</SelectItem>
                  <SelectItem value="API_KEY">API key</SelectItem>
                  <SelectItem value="BASIC">Basic</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1.5">
              <Label className="text-xs">Format</Label>
              <Select
                value={form.format}
                disabled={!canManage}
                onValueChange={(v) => setForm({ ...form, format: v })}
              >
                <SelectTrigger className="h-8 text-xs">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="JSON">JSON</SelectItem>
                  <SelectItem value="CSV">CSV</SelectItem>
                </SelectContent>
              </Select>
            </div>
            {form.authType === "BASIC" && (
              <div className="space-y-1.5">
                <Label className="text-xs">Username</Label>
                <Input
                  className="h-8 text-xs"
                  value={form.username || ""}
                  disabled={!canManage}
                  onChange={(e) => setForm({ ...form, username: e.target.value })}
                />
              </div>
            )}
            {(form.authType === "API_KEY" || form.authType === "BASIC") && (
              <div className="space-y-1.5">
                <Label className="text-xs">
                  {form.authType === "BASIC" ? "Password" : "API key"}
                  {form.apiKeyConfigured ? " (set — leave blank to keep)" : ""}
                </Label>
                <Input
                  className="h-8 text-xs"
                  type="password"
                  value={apiKey}
                  disabled={!canManage}
                  onChange={(e) => setApiKey(e.target.value)}
                  placeholder={form.apiKeyConfigured ? "••••••••" : ""}
                />
              </div>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-6 pt-1">
            <label className="flex items-center gap-2 text-xs text-gray-700">
              <Switch
                checked={form.enabled}
                disabled={!canManage}
                onCheckedChange={(v) => setForm({ ...form, enabled: v })}
              />
              Enabled
            </label>
            <label className="flex items-center gap-2 text-xs text-gray-700">
              <Switch
                checked={form.autoExportOnApprove}
                disabled={!canManage}
                onCheckedChange={(v) => setForm({ ...form, autoExportOnApprove: v })}
              />
              Auto-export on PO approve
            </label>
          </div>

          {form.lastTestStatus && (
            <p className="text-[11px] text-gray-500">
              Last test:{" "}
              <span className={form.lastTestStatus === "OK" ? "text-emerald-700" : "text-red-600"}>
                {form.lastTestStatus}
              </span>
              {form.lastTestMessage ? ` — ${form.lastTestMessage}` : ""}
            </p>
          )}

          {canManage && (
            <div className="flex gap-2 pt-1">
              <Button type="submit" size="sm" className="h-8 text-xs" disabled={saving}>
                {saving ? <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" /> : <Save className="mr-1.5 h-3.5 w-3.5" />}
                Save
              </Button>
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="h-8 text-xs"
                disabled={testing}
                onClick={handleTest}
              >
                {testing ? <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" /> : <Send className="mr-1.5 h-3.5 w-3.5" />}
                Test connection
              </Button>
            </div>
          )}
        </form>
      </div>

      {recent.length > 0 && (
        <div className="border border-gray-200 rounded overflow-hidden">
          <div className="px-4 py-3 border-b border-gray-100">
            <p className="text-xs font-medium text-gray-700">Recent exports</p>
          </div>
          <div className="divide-y divide-gray-50">
            {recent.map((j) => (
              <div key={j.id} className="px-4 py-2 flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <p className="text-xs font-medium text-gray-900">PO #{j.poId}</p>
                  <p className="text-[10px] text-gray-400 truncate">
                    {j.lastError || j.idempotencyKey || j.sentAt || j.createdAt}
                  </p>
                </div>
                <span
                  className={`text-[10px] font-medium px-2 py-0.5 rounded ${
                    j.status === "SENT"
                      ? "bg-emerald-100 text-emerald-700"
                      : j.status === "FAILED"
                        ? "bg-red-100 text-red-700"
                        : j.status === "SKIPPED"
                          ? "bg-gray-100 text-gray-600"
                          : "bg-amber-100 text-amber-800"
                  }`}
                >
                  {j.status}
                </span>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
