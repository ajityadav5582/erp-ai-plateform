/**
 * Helpers for working with document numbers (sales invoices, etc.).
 *
 * Document numbers are stored as ASCII strings. These helpers provide
 * formatting, parsing and validation without changing the stored value.
 */

export interface ParsedDocumentNumber {
  prefix: string;
  number: number;
  branchCode?: string;
  fiscalYear?: string;
  raw: string;
}

/** IRD-style: SL000001-HO-083/84 */
const IRD_PATTERN = /^([A-Z]+)(\d+)-([A-Z]+)-(\d{2,4}\/\d{2,4})$/;

/** Simple: SO-000042 */
const SIMPLE_PATTERN = /^([A-Z]+-?)(\d+)$/;

export function parseDocumentNumber(value: string | null | undefined): ParsedDocumentNumber | null {
  if (!value) return null;
  const v = value.trim();
  let m = v.match(IRD_PATTERN);
  if (m && m[1] !== undefined && m[2] !== undefined) {
    return { prefix: m[1], number: parseInt(m[2], 10), branchCode: m[3], fiscalYear: m[4], raw: v };
  }
  m = v.match(SIMPLE_PATTERN);
  if (m && m[1] !== undefined && m[2] !== undefined) {
    return { prefix: m[1], number: parseInt(m[2], 10), raw: v };
  }
  return { prefix: '', number: NaN, raw: v };
}

export function formatDocumentNumber(prefix: string, number: number, width = 6): string {
  return `${prefix}${String(number).padStart(width, '0')}`;
}

export function formatIrdDocumentNumber(prefix: string, number: number, branchCode: string, fiscalYear: string, width = 6): string {
  const bc = (branchCode || 'HO').trim().toUpperCase();
  return `${prefix}${String(number).padStart(width, '0')}-${bc}-${fiscalYear}`;
}

export function isValidDocumentNumber(value: string | null | undefined): boolean {
  if (!value) return false;
  const p = parseDocumentNumber(value);
  return p !== null && !Number.isNaN(p.number);
}

/** Render an ASCII number using Devanagari digits (Nepali). */
const ASCII_TO_DEVANAGARI: Record<string, string> = {
  '0': '०', '1': '१', '2': '२', '3': '३', '4': '४',
  '5': '५', '6': '६', '7': '७', '8': '८', '9': '९',
};

export function toNepaliDigits(value: string | number): string {
  return String(value).replace(/[0-9]/g, (d) => ASCII_TO_DEVANAGARI[d] ?? d);
}
