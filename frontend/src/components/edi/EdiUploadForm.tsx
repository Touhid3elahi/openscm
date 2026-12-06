"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import type { DemoUser } from "@/lib/demoUser";

export type EdiUploadFormLabels = {
  title: string;
  hint: string;
  upload: string;
  uploading: string;
  chooseFile: string;
  accepted: string;
  rejected: string;
  details: string;
  refresh: string;
};

type Outcome =
  | { kind: "accepted"; messageId: number }
  | { kind: "rejected"; messageId: number | null; detail: string; errors: string[] };

/** Uploads an X12 856 or 810 file to POST /api/edi/inbound (multipart) and lists any validation errors. */
export function EdiUploadForm({ labels, demoUser }: { labels: EdiUploadFormLabels; demoUser: DemoUser }) {
  const router = useRouter();
  const [file, setFile] = useState<File | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [outcome, setOutcome] = useState<Outcome | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function submit() {
    if (submitting) return;
    setOutcome(null);
    setError(null);
    if (!file) {
      setError(labels.chooseFile);
      return;
    }
    setSubmitting(true);
    try {
      const body = new FormData();
      body.append("file", file);
      const res = await fetch("/api/edi/inbound", {
        method: "POST",
        headers: { "X-Demo-User": demoUser },
        body,
      });
      const data: unknown = await res.json().catch(() => null);
      const record = data && typeof data === "object" ? (data as Record<string, unknown>) : {};
      const messageId = typeof record.messageId === "number" ? record.messageId : null;
      if (res.ok && messageId !== null) {
        setOutcome({ kind: "accepted", messageId });
      } else {
        const errors = Array.isArray(record.errors) ? record.errors.filter((e) => typeof e === "string") : [];
        const detail = typeof record.detail === "string" ? record.detail : `HTTP ${res.status}`;
        setOutcome({ kind: "rejected", messageId, detail, errors });
      }
      router.refresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Request failed");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        void submit();
      }}
      className="space-y-3 rounded-lg border border-slate-200 bg-white p-4"
    >
      <h2 className="text-sm font-semibold text-slate-800">{labels.title}</h2>
      <p className="text-xs text-slate-500">{labels.hint}</p>
      <div className="flex flex-wrap items-center gap-3">
        <input
          type="file"
          accept=".x12,.edi,.txt,text/plain"
          aria-label={labels.title}
          onChange={(e) => setFile(e.target.files?.[0] ?? null)}
          disabled={submitting}
          className="text-sm"
        />
        <Button type="submit" size="sm" disabled={submitting} className="bg-blue-800 text-white hover:bg-blue-900">
          {submitting ? labels.uploading : labels.upload}
        </Button>
        <Button type="button" variant="outline" size="sm" onClick={() => router.refresh()}>
          {labels.refresh}
        </Button>
      </div>

      {error && (
        <p role="alert" className="rounded border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700">
          {error}
        </p>
      )}
      {outcome?.kind === "accepted" && (
        <p role="status" className="rounded border border-green-200 bg-green-50 px-3 py-2 text-sm text-green-800">
          {labels.accepted}{" "}
          <Link href={`/edi/messages/${outcome.messageId}`} className="underline">
            {labels.details}
          </Link>
        </p>
      )}
      {outcome?.kind === "rejected" && (
        <div role="alert" className="space-y-1 rounded border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700">
          <p className="font-medium">
            {labels.rejected} {outcome.messageId !== null && (
              <Link href={`/edi/messages/${outcome.messageId}`} className="underline">
                {labels.details}
              </Link>
            )}
          </p>
          {outcome.errors.length > 0 ? (
            <ul className="list-disc pl-5">
              {outcome.errors.map((e, i) => (
                <li key={i}>{e}</li>
              ))}
            </ul>
          ) : (
            <p>{outcome.detail}</p>
          )}
        </div>
      )}
    </form>
  );
}
