"use client";

import { useEffect, useState } from "react";
import {
  punchoutSupplierApi,
  type PunchoutSupplierConnectionDto,
} from "@/lib/api";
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
import { Loader2, Save, ShoppingBag, Send } from "lucide-react";

const EMPTY: PunchoutSupplierConnectionDto = {
  name: "Supplier punchout",
  supplierPunchoutUrl: "",
  fromIdentity: "ProcureProBuyer",
  toIdentity: "SupplierNetwork",
  deliveryMode: "STUB",
  enabled: false,
};

export function PunchoutSettingsPanel() {
  const { toast } = useToast();
  const hasPermission = useAuthStore((s) => s.hasPermission);
  const canManage =
    hasPermission("integrations:manage") || hasPermission("settings:update");

  const [form, setForm] = useState<PunchoutSupplierConnectionDto>(EMPTY);
  const [sharedSecret, setSharedSecret] = useState("");
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [testing, setTesting] = useState(false);

  const load = async () => {
    try {
      setLoading(true);
      const conn = await punchoutSupplierApi.getConnection();
      if (conn && "configured" in conn && conn.configured === false) {
        setForm(EMPTY);
      } else if (conn && "name" in conn) {
        setForm({ ...EMPTY, ...conn });
      }
    } catch (err) {
      toast({
        title: "Could not load punchout settings",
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
      const saved = await punchoutSupplierApi.upsertConnection({
        name: form.name,
        supplierPunchoutUrl: form.supplierPunchoutUrl || undefined,
        fromIdentity: form.fromIdentity,
        toIdentity: form.toIdentity,
        sharedSecret: sharedSecret || undefined,
        deliveryMode: form.deliveryMode,
        enabled: form.enabled,
      });
      setForm({ ...EMPTY, ...saved });
      setSharedSecret("");
      toast({ title: "Punchout connection saved" });
    } catch (err) {
      toast({
        title: "Save failed",
        description: err instanceof Error ? err.message : "Failed",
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
      const result = await punchoutSupplierApi.testConnection();
      toast({
        title: result.ok ? "Connection OK" : "Connection failed",
        description: result.message,
        variant: result.ok ? "default" : "destructive",
      });
      load();
    } catch (err) {
      toast({
        title: "Test failed",
        description: err instanceof Error ? err.message : "Failed",
        variant: "destructive",
      });
    } finally {
      setTesting(false);
    }
  }

  if (loading) {
    return (
      <div className="border border-gray-200 rounded p-6 flex justify-center">
        <Loader2 className="h-5 w-5 animate-spin text-gray-400" />
      </div>
    );
  }

  return (
    <div className="border border-gray-200 rounded overflow-hidden">
      <div className="flex items-center justify-between px-4 py-3 border-b border-gray-100">
        <div className="flex items-center gap-2">
          <ShoppingBag className="h-4 w-4 text-gray-500" />
          <div>
            <p className="text-xs font-medium text-gray-700">External supplier punchout</p>
            <p className="text-[10px] text-gray-400">
              PunchOutSetupRequest cXML → supplier catalog → draft PR
            </p>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <span className="text-[10px] text-gray-500">Enabled</span>
          <Switch
            checked={form.enabled}
            disabled={!canManage}
            onCheckedChange={(v) => setForm({ ...form, enabled: v })}
          />
        </div>
      </div>
      <form onSubmit={handleSave} className="p-4 space-y-3">
        <div className="grid grid-cols-2 gap-3">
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
                <SelectItem value="STUB">Stub — local simulate page</SelectItem>
                <SelectItem value="HTTP">HTTP — Form POST to supplier URL</SelectItem>
              </SelectContent>
            </Select>
          </div>
        </div>
        <div className="space-y-1.5">
          <Label className="text-xs">Supplier punchout URL</Label>
          <Input
            className="h-8 text-xs"
            placeholder="https://supplier.example/punchout"
            value={form.supplierPunchoutUrl || ""}
            disabled={!canManage}
            onChange={(e) => setForm({ ...form, supplierPunchoutUrl: e.target.value })}
          />
        </div>
        <div className="grid grid-cols-2 gap-3">
          <div className="space-y-1.5">
            <Label className="text-xs">From identity</Label>
            <Input
              className="h-8 text-xs"
              value={form.fromIdentity || ""}
              disabled={!canManage}
              onChange={(e) => setForm({ ...form, fromIdentity: e.target.value })}
            />
          </div>
          <div className="space-y-1.5">
            <Label className="text-xs">To identity</Label>
            <Input
              className="h-8 text-xs"
              value={form.toIdentity || ""}
              disabled={!canManage}
              onChange={(e) => setForm({ ...form, toIdentity: e.target.value })}
            />
          </div>
        </div>
        <div className="space-y-1.5">
          <Label className="text-xs">
            Shared secret {form.sharedSecretSet ? "(set — leave blank to keep)" : ""}
          </Label>
          <Input
            className="h-8 text-xs"
            type="password"
            placeholder={form.sharedSecretMasked || "cXML SharedSecret"}
            value={sharedSecret}
            disabled={!canManage}
            onChange={(e) => setSharedSecret(e.target.value)}
          />
        </div>
        {form.lastTestStatus && (
          <p className="text-[10px] text-gray-500">
            Last test: {form.lastTestStatus}
            {form.lastTestMessage ? ` — ${form.lastTestMessage}` : ""}
          </p>
        )}
        {canManage && (
          <div className="flex gap-2 pt-1">
            <Button type="submit" size="sm" className="h-8 text-xs" disabled={saving}>
              {saving ? <Loader2 className="h-3.5 w-3.5 mr-1 animate-spin" /> : <Save className="h-3.5 w-3.5 mr-1" />}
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
              {testing ? <Loader2 className="h-3.5 w-3.5 mr-1 animate-spin" /> : <Send className="h-3.5 w-3.5 mr-1" />}
              Test
            </Button>
          </div>
        )}
      </form>
    </div>
  );
}
