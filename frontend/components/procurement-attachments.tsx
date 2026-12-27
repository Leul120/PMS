"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { attachmentApi, workflowApi, type AttachmentDto } from "@/lib/api";
import { useToast } from "@/hooks/use-toast";
import { Button } from "@/components/ui/button";
import { Loader2, Paperclip, Download, Trash2, FileText } from "lucide-react";
import { OfficialDocumentIssueDialog } from "@/components/official-document-issue-dialog";

interface ProcurementAttachmentsProps {
  /** REQUISITION | PURCHASE_ORDER | CHANGE_ORDER */
  entityType: string;
  entityId: string | number | null | undefined;
  /** Whether the current user may upload/delete attachments here. Defaults to true. */
  canUpload?: boolean;
  className?: string;
}

function formatSize(bytes?: number) {
  if (bytes == null) return "";
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function ProcurementAttachments({
  entityType,
  entityId,
  canUpload = true,
  className = "",
}: ProcurementAttachmentsProps) {
  const { toast } = useToast();
  const fileInputRef = useRef<HTMLInputElement>(null);
  const [files, setFiles] = useState<AttachmentDto[]>([]);
  const [loading, setLoading] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [downloadingId, setDownloadingId] = useState<number | null>(null);
  const [issuing, setIssuing] = useState(false);
  const [canIssueLetter, setCanIssueLetter] = useState(false);
  const [issueBinding, setIssueBinding] = useState<{ templateKey?: string; stampKey?: string; transitionId?: number }>({});

  const load = useCallback(async () => {
    if (entityId == null) return;
    try {
      setLoading(true);
      const data = await attachmentApi.list(entityType, entityId);
      setFiles(data || []);
    } catch (err) {
      toast({
        title: "Failed to load attachments",
        description: err instanceof Error ? err.message : "Please try again.",
        variant: "destructive",
      });
    } finally {
      setLoading(false);
    }
  }, [entityType, entityId, toast]);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    workflowApi.listDefinitions()
      .then(definitions => { const transition = definitions.find(def => def.active !== false && def.entityType === entityType)?.transitions?.find(item => item.actionKey === "ISSUE_LETTER"); setCanIssueLetter(Boolean(transition)); setIssueBinding({ templateKey: transition?.templateKey, stampKey: transition?.stampKey, transitionId: transition?.id }); })
      .catch(() => { setCanIssueLetter(false); setIssueBinding({}); });
  }, [entityType]);

  async function handleFileSelected(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file || entityId == null) return;
    try {
      setUploading(true);
      await attachmentApi.upload(entityType, entityId, file, file.name);
      toast({ title: "File attached" });
      load();
    } catch (err) {
      toast({
        title: "Upload failed",
        description: err instanceof Error ? err.message : "Please try again.",
        variant: "destructive",
      });
    } finally {
      setUploading(false);
    }
  }

  async function handleDownload(a: AttachmentDto) {
    try {
      setDownloadingId(a.id);
      const token =
        typeof window !== "undefined"
          ? JSON.parse(sessionStorage.getItem("auth-storage") || "{}")?.state?.token
          : null;
      const headers: Record<string, string> = {};
      if (token) headers["Authorization"] = `Bearer ${token}`;
      const response = await fetch(attachmentApi.downloadUrl(a.id), { headers });
      if (!response.ok) throw new Error("Download failed");
      const blob = await response.blob();
      const blobUrl = URL.createObjectURL(blob);
      const anchor = document.createElement("a");
      anchor.href = blobUrl;
      anchor.download = a.originalFilename || a.documentName || "file";
      document.body.appendChild(anchor);
      anchor.click();
      document.body.removeChild(anchor);
      URL.revokeObjectURL(blobUrl);
    } catch (err) {
      toast({
        title: "Download failed",
        description: err instanceof Error ? err.message : "Could not download file",
        variant: "destructive",
      });
    } finally {
      setDownloadingId(null);
    }
  }

  async function handleDelete(id: number) {
    try {
      await attachmentApi.delete(id);
      toast({ title: "Attachment removed" });
      load();
    } catch (err) {
      toast({
        title: "Failed to remove attachment",
        description: err instanceof Error ? err.message : "Please try again.",
        variant: "destructive",
      });
    }
  }

  if (entityId == null) return null;

  return (
    <div className={`space-y-1.5 ${className}`}>
      <div className="flex items-center justify-between">
        <p className="text-gray-500 text-xs flex items-center gap-1.5">
          <Paperclip className="h-3.5 w-3.5" />
          Attachments {files.length > 0 && `(${files.length})`}
        </p>
        {canIssueLetter && <Button type="button" variant="outline" size="sm" className="h-7 text-xs" onClick={() => setIssuing(true)}>
          <FileText className="mr-1 h-3.5 w-3.5" /> Issue letter
        </Button>}
        {canUpload && (
          <>
            <input
              ref={fileInputRef}
              type="file"
              className="hidden"
              onChange={handleFileSelected}
            />
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-7 px-2 text-[11px] gap-1"
              disabled={uploading}
              onClick={() => fileInputRef.current?.click()}
            >
              {uploading ? <Loader2 className="h-3 w-3 animate-spin" /> : <Paperclip className="h-3 w-3" />}
              Attach file
            </Button>
          </>
        )}
      </div>
      <OfficialDocumentIssueDialog open={issuing} onOpenChange={setIssuing} entityType={entityType} entityId={Number(entityId)} {...issueBinding} />

      {loading ? (
        <div className="flex justify-center py-3">
          <Loader2 className="h-4 w-4 animate-spin text-gray-400" />
        </div>
      ) : files.length === 0 ? (
        <p className="text-[11px] text-gray-400 py-1">No files attached yet.</p>
      ) : (
        <div className="border border-gray-100 rounded divide-y">
          {files.map((a) => (
            <div key={a.id} className="flex items-center justify-between gap-2 px-2 py-1.5 text-[11px]">
              <div className="flex items-center gap-1.5 min-w-0">
                <FileText className="h-3.5 w-3.5 text-gray-400 flex-shrink-0" />
                <span className="truncate font-medium text-gray-700">
                  {a.documentName || a.originalFilename || "File"}
                </span>
                {a.sizeBytes != null && (
                  <span className="text-gray-400 flex-shrink-0">{formatSize(a.sizeBytes)}</span>
                )}
              </div>
              <div className="flex items-center gap-0.5 flex-shrink-0">
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  className="h-6 w-6 p-0"
                  disabled={downloadingId === a.id}
                  onClick={() => handleDownload(a)}
                  aria-label="Download"
                >
                  {downloadingId === a.id ? (
                    <Loader2 className="h-3 w-3 animate-spin" />
                  ) : (
                    <Download className="h-3 w-3" />
                  )}
                </Button>
                {canUpload && (
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    className="h-6 w-6 p-0 text-red-500 hover:text-red-600"
                    onClick={() => handleDelete(a.id)}
                    aria-label="Remove"
                  >
                    <Trash2 className="h-3 w-3" />
                  </Button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
