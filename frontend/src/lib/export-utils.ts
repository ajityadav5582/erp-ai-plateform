import { axiosInstance } from "@/services/http-client";
import { toast } from "sonner";

/**
 * Options for {@link downloadBackendExport}.
 */
export interface DownloadBackendExportOptions {
  /** Backend export endpoint (e.g. `/api/v1/reports/vat/annex-10/export/pdf`) */
  url: string;
  /** Query parameters to send with the request */
  params?: Record<string, string | number | boolean | undefined>;
  /** Fallback filename if Content-Disposition header is missing */
  fallbackFilename: string;
}

/**
 * Downloads a file from a backend export endpoint using the authenticated
 * Axios instance. Handles JSON error payloads embedded in Blob responses so
 * real error messages surface in toasts instead of generic network errors.
 */
export async function downloadBackendExport(options: DownloadBackendExportOptions): Promise<void> {
  const { url, params = {}, fallbackFilename } = options;

  try {
    const response = await axiosInstance.get<Blob>(url, {
      params,
      responseType: "blob",
    });

    const blob = response.data as Blob;

    // If the backend returned a JSON error inside the Blob (e.g. 500 with
    // application/json body), parse it and show the real message.
    if (blob.type === "application/json" || blob.type === "text/json") {
      const text = await blob.text();
      try {
        const errorJson = JSON.parse(text);
        const message = errorJson.error || errorJson.message || "Export failed";
        toast.error("Export failed", { description: message });
        return;
      } catch {
        // Not valid JSON, fall through to normal download
      }
    }

    const urlBlob = window.URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = urlBlob;

    // Try to extract filename from Content-Disposition header
    const contentDisposition = response.headers["content-disposition"];
    let filename = fallbackFilename;
    if (contentDisposition) {
      const match = contentDisposition.match(/filename[^;=\n]*=((['"]).*?\2|[^;\n]*)/);
      if (match?.[1]) {
        filename = match[1].replace(/['"]/g, "");
      }
    }

    link.download = filename;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    window.URL.revokeObjectURL(urlBlob);

    toast.success("Exported successfully");
  } catch (err) {
    const message =
      err instanceof Error ? err.message : typeof err === "object" && err !== null && "message" in err
        ? String((err as { message?: unknown }).message)
        : "Export failed";
    toast.error("Export failed", { description: message });
  }
}

/**
 * Options for {@link exportRowsToCsv}.
 */
export interface ExportRowsToCsvOptions {
  /** Column headers */
  headers: string[];
  /** Row data, each row as an array of cell values */
  rows: string[][];
  /** Output filename (without .csv extension) */
  filename: string;
}

/**
 * Exports rows to a CSV file with UTF-8 BOM so Excel renders Nepali/Devanagari
 * text correctly. Fields containing commas, quotes, or newlines are escaped.
 */
export function exportRowsToCsv(options: ExportRowsToCsvOptions): void {
  const { headers, rows, filename } = options;

  const sb: string[] = [];
  sb.push("\uFEFF"); // UTF-8 BOM for Excel compatibility

  // Header row
  sb.push(headers.map(h => escapeCsv(h)).join(","));

  // Data rows
  for (const row of rows) {
    sb.push(row.map(cell => escapeCsv(cell ?? "")).join(","));
  }

  const csvContent = sb.join("\n");
  const blob = new Blob([csvContent], { type: "text/csv;charset=utf-8" });
  const url = window.URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = `${filename}.csv`;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  window.URL.revokeObjectURL(url);
}

/**
 * Escapes a CSV field value per RFC 4180: wraps in quotes if it contains
 * commas, quotes, or newlines; doubles any internal quotes.
 */
function escapeCsv(value: string): string {
  const needsQuotes = value.includes(",") || value.includes('"') || value.includes("\n") || value.includes("\r");
  if (!needsQuotes) return value;
  return `"${value.replace(/"/g, '""')}"`;
}
