"use client";
import { useEffect, useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useToast } from "@/hooks/use-toast";
import { officialDocumentsApi, type OfficialDocumentTemplate, type OfficialDocumentStamp } from "@/lib/api";

export function OfficialDocumentsSettingsPanel() {
 const { toast } = useToast(); const [items,setItems]=useState<OfficialDocumentTemplate[]>([]);
 const [stamps,setStamps]=useState<OfficialDocumentStamp[]>([]); const [stampKey,setStampKey]=useState(""); const [stampName,setStampName]=useState(""); const [stampFile,setStampFile]=useState<File|null>(null);
 const [key,setKey]=useState(""); const [name,setName]=useState(""); const [language,setLanguage]=useState("am"); const [content,setContent]=useState("");
 const load=async()=>{try{const [templates,seals]=await Promise.all([officialDocumentsApi.templates(),officialDocumentsApi.stamps()]);setItems(templates);setStamps(seals)}catch(e){toast({title:"Could not load document settings",description:e instanceof Error?e.message:"Try again",variant:"destructive"})}}; useEffect(()=>{void load()},[]);
 const save=async()=>{try{await officialDocumentsApi.saveTemplate({assetKey:key,name,language,editableContent:content}); toast({title:"Template saved"}); setKey("");setName("");setContent("");load();}catch(e){toast({title:"Could not save template",description:e instanceof Error?e.message:"Try again",variant:"destructive"})}};
 const upload=async()=>{if(!stampFile)return;try{await officialDocumentsApi.uploadStamp(stampKey,stampName,stampFile);toast({title:"Stamp uploaded"});setStampKey("");setStampName("");setStampFile(null);load()}catch(e){toast({title:"Could not upload stamp",description:e instanceof Error?e.message:"Try again",variant:"destructive"})}};
 return <div className="space-y-4 rounded-lg border border-border bg-card p-5"><div><h2 className="text-sm font-semibold">Official letters & templates</h2><p className="text-xs text-muted-foreground">Create tenant-owned Handlebars templates. Example: {"{{vendorName}}"}.</p></div>
 <div className="grid gap-3 sm:grid-cols-3"><div><Label>Template key</Label><Input value={key} onChange={e=>setKey(e.target.value)} placeholder="AWARD_LETTER_AM"/></div><div><Label>Name</Label><Input value={name} onChange={e=>setName(e.target.value)} placeholder="Award letter"/></div><div><Label>Language</Label><Input value={language} onChange={e=>setLanguage(e.target.value)} placeholder="am or en"/></div></div>
 <div><Label>Editable content</Label><textarea value={content} onChange={e=>setContent(e.target.value)} className="mt-1 min-h-40 w-full rounded-md border bg-background p-3 text-sm" placeholder="Dear {{vendorName}},&#10;&#10;..."/></div><Button onClick={save} disabled={!key.trim()||!name.trim()||!content.trim()}>Save template</Button>
 <div className="space-y-2">{items.map(t=><div key={t.id} className="rounded border p-3 text-xs"><b>{t.name}</b> <span className="text-muted-foreground">{t.assetKey} · {t.language || "—"} · v{t.version}</span></div>)}</div>
 <div className="border-t pt-4"><h3 className="text-sm font-semibold">Official stamps and seals</h3><div className="mt-3 grid gap-3 sm:grid-cols-3"><Input value={stampKey} onChange={e=>setStampKey(e.target.value)} placeholder="PROCUREMENT_SEAL"/><Input value={stampName} onChange={e=>setStampName(e.target.value)} placeholder="Procurement seal"/><Input type="file" accept="image/*" onChange={e=>setStampFile(e.target.files?.[0]||null)}/></div><Button className="mt-3" variant="outline" onClick={upload} disabled={!stampKey||!stampName||!stampFile}>Upload stamp</Button><div className="mt-3 space-y-2">{stamps.map(s=><div key={s.id} className="rounded border p-3 text-xs"><b>{s.name}</b> <span className="text-muted-foreground">{s.assetKey} · v{s.version}</span></div>)}</div></div></div>;
}
