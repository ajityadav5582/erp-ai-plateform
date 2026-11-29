# Document Numbering — Analysis & Enhancement Suggestions

Scope: sales invoices (and the parallel numbering schemes used across POS, procurement,
finance, inventory). Based on a full-codebase review of the numbering services, domain
sequences, repositories, and consumers.

## 1. Current state

### 1.1 Where numbers come from

| Module | Service | Sequence table | Format |
|---|---|---|---|
| Sales | `SalesDocumentNumberService` | `sales_document_sequences` | `SL000001-BRA-083/84` (IRD) or `SO-000042` |
| POS | `PosDocumentNumberService` | `pos_document_sequences` | `POS-FY3-000001` |
| Procurement | `DocumentNumberService` (platform) | `document_sequences` | `PO-000042` |
| Finance | `DocumentNumberService` (platform) | `document_sequences` | `JV-2081-000001` |
| Inventory | `DocumentNumberService` (platform) | `document_sequences` | `TRF-...` |

Sales invoices use `nextFormattedNumber(...)` producing the Nepal IRD pattern
`<prefix><000001>-<branchCode>-<fiscalYearCode>` (e.g. `SL000001-HO-083/84`).

### 1.2 Concurrency & correctness

- Pessimistic write lock (`PESSIMISTIC_WRITE`) on the counter row inside a transaction.
- Postgres fast path: atomic `INSERT ... ON CONFLICT DO UPDATE ... RETURNING` upsert.
- Fallback to load-increment-save when not Postgres.
- Sequence row is scoped to `(tenant, company, document_type, period_key)` and resets per
  fiscal year / branch (period key encodes both).

### 1.3 Strengths

- Gap-free within a period (allocation happens in the same transaction as the insert).
- Tenant/company scoped; no cross-tenant leakage.
- IRD-compliant sequential series for tax invoices.
- Branch + fiscal-year encoded in the number itself.

## 2. Gaps & risks identified

1. **Duplicated, divergent implementations.** Sales, POS, procurement, finance and
   inventory each ship their own copy of essentially the same `DocumentNumberService`
   (platform shared vs. module-local). Bug fixes (e.g. the Postgres detection cache)
   must be applied N times and routinely drift.
2. **Cached DB-vendor detection.** `isPostgres` is a `volatile Boolean` computed once per
   JVM. In mixed/test environments (H2 in tests, Postgres in prod) the cached value can be
   wrong for the lifetime of the bean, silently disabling the atomic upsert path.
3. **Hardcoded format.** Prefix (`"SL"`), width (`6`), separators (`-`), branch code
   fallback (`"HO"`), fiscal-year fallback (`"081/82"`) are literals in service code.
   Companies cannot configure their own series (e.g. `INV-0001`, `TI-2081-0001`).
4. **No configuration entity / admin UI.** There is no `document_number_config` table to
   store per-(tenant, company, document type, branch) format, width, reset policy, or
   starting value. Resuming a series requires a DB migration (`startAt(..., resumeAfter)`).
5. **Period key is ad-hoc.** Sales builds `"FY" + fiscalYearId + "_B" + branchId` and
   truncates to 20 chars; POS uses `"FY3"`; others use fiscal-year codes. Inconsistent
   and collision-prone (truncation can merge two scopes).
6. **No idempotency / retry safety.** If the insert fails after allocation, the number is
   consumed (gap) — acceptable for IRD gap-free? Actually IRD wants no gaps, so a failed
   insert that already incremented the counter creates a gap. There is no
   "reserve then commit" two-phase or compensation.
7. **No audit trail.** No record of who allocated which number, when, and for which
   document. `lastAllocatedAt` exists but no user/branch/document linkage.
8. **No void/cancellation handling.** Cancelled invoices keep their number (correct for
   IRD), but there is no explicit "voided" marker or reason, and no report of gaps.
9. **No validation of manual numbers.** Purchase invoices accept a supplier's own number
   (correct), but there is no format validation or duplicate detection across the
   (tenant, company, supplier) scope beyond the DB constraint.
10. **No preview / "next number" query.** UI cannot show "next invoice number will be X"
    without allocating (which consumes a number).
11. **No checksum / validation digit** for offline verification of printed invoices.
12. **No localization.** Numbers are always ASCII; Nepali-digit rendering is a UI concern
    only.
13. **No central registry.** Each module defines its own `DOCUMENT_TYPE` constants as
    strings; typos create phantom sequences.
14. **Frontend has no number-format awareness.** It treats `invoiceNumber` as an opaque
    string everywhere; no formatting helpers, no validation.

## 3. Enhancement proposals (prioritized)

### P0 — Correctness & maintainability

**E1. Unify numbering into one shared service.**
Move `DocumentNumberService` (platform) to be the single implementation and delete the
module-local copies (sales, pos). Have each module inject the shared bean with a
`documentType` namespace prefix (e.g. `SALES.SALES_INVOICE`). Keep module-specific
formatting (IRD pattern) as a strategy, not a separate service.

**E2. Fix DB-vendor detection.**
Replace the cached `volatile Boolean` with a per-call check, or better, inject a
`DatabaseVendor` bean resolved at startup from `spring.datasource.url` / a property.
Never cache a value that can differ between test and prod profiles.

**E3. Centralize document-type constants.**
Create an enum `DocumentType` in `platform/shared` with all known types
(`SALES_INVOICE`, `SALES_ORDER`, `POS_TRANSACTION`, `PURCHASE_ORDER`, …) and a
`code()` method. Services pass `DocumentType.SALES_INVOICE.code()`.

### P1 — Configurability

**E4. Configurable number format per scope.**
Add table `document_number_configs`:
```
tenant_id, company_id, branch_id (nullable), document_type,
prefix, suffix, width, separator, reset_policy (YEARLY|MONTHLY|NEVER),
start_value, current_value, is_active
```
Service resolves config by most-specific scope (branch > company > tenant > default) and
formats accordingly. Admin endpoint to CRUD configs.

**E5. Preview without consuming.**
Add `peekNextNumber(...)` that reads `current_value + 1` under a shared/read lock (or
just reads) and formats, without incrementing. Mark clearly as non-authoritative.

**E6. Resume / reseed endpoint.**
Admin API to set `current_value` for a scope (with audit log) instead of requiring a
migration. Guard with permission `DOCUMENT_NUMBER_ADMIN`.

### P2 — Audit & compliance

**E7. Allocation audit log.**
Table `document_number_allocations` recording `(tenant, company, document_type, period,
allocated_value, formatted_number, allocated_at, allocated_by_user, document_id,
document_type_ref)`. Inserted in the same transaction as allocation.

**E8. Void tracking.**
Add `voided_at`, `void_reason`, `voided_by` to invoices/returns already; expose a
"number gaps" report that lists allocated-but-missing numbers per period for IRD audit.

**E9. Idempotency key on allocation.**
Accept an optional `idempotencyKey` (e.g. the request's idempotency key). If a number
was already allocated for that key, return it instead of incrementing. Prevents gaps on
retries.

**E10. Two-phase reserve/commit (optional).**
For non-IRD documents, allow `reserve()` then `commit()`/`release()` so a failed insert
does not consume a number. Keep IRD series strictly allocate-on-insert.

### P3 — UX & validation

**E11. Frontend number helpers.**
Add `formatDocumentNumber`, `parseDocumentNumber`, `validateDocumentNumber` utilities in
`frontend/src/utils/` and a shared `DocumentNumber` component that renders with
monospace styling and copy button.

**E12. Number search.**
Backend: case-insensitive partial match already exists for sales (`searchByNumber`).
Extend to all document types and add a global "find document by number" endpoint.

**E13. Checksum digit (optional).**
Append a Luhn/mod-97 check digit to printed numbers for offline verification. Only for
non-IRD series (IRD numbers must match the filed series exactly).

**E14. Nepali-digit rendering.**
UI toggle to render numbers in Devanagari digits; keep storage ASCII.

## 4. Recommended implementation order

1. E2 (fix vendor detection) — 1 day, low risk.
2. E3 (enum constants) — 1 day.
3. E1 (unify service) — 3-5 days, medium risk; do module by module.
4. E4 (config table + resolver) — 5-7 days; biggest value.
5. E5/E6 (preview + reseed) — 2 days.
6. E7 (audit log) — 2 days.
7. E9 (idempotency) — 2 days.
8. E11/E12 (frontend) — 3 days.

## 5. Notes on IRD compliance

- IRD tax-invoice series must remain sequential and gap-free within a fiscal year and
  branch. Any enhancement that allows reuse, resequencing, or manual override of an
  already-issued IRD number is non-compliant and must be restricted to non-tax
  documents (orders, quotations, internal transfers).
- Cancelled invoices must retain their number; do not recycle.
- Credit/debit notes must reference the original invoice number (already done).

## 6. Quick wins (can ship independently)

- Add `@Column(unique = ...)` already present; ensure DB-level unique constraints exist
  for all sequence tables (verify via Flyway).
- Add an integration test that allocates 1000 numbers concurrently and asserts no
  duplicates (stress test).
- Log the allocated number at INFO in every service (some already do).
- Expose `/actuator` metric `document_numbers_allocated_total{module,type}`.

---
*Generated from codebase analysis. No code changes made.*
</environment_details><|end|><|start|> assistant<|channel|>analysis<|message|>I've created a comprehensive analysis document. Now I should complete the task. Let me verify the file was created.<|end|><|start|><|start|>assistant to=attempt_completion<|channel|>analysis <|constrain|>xml<|message|><rfl:parameter name="result">
Created `docs/DOCUMENT_NUMBER_ENHANCEMENTS.md` with a full analysis of the document-numbering subsystem (sales invoices and parallel schemes across POS, procurement, finance, inventory) and 14 prioritized enhancement proposals (P0–P3), an implementation roadmap, IRD-compliance notes, and quick wins. No code changes were made.
