# Branch Implementation – System Design Analysis & Gap Report

## 1. System Design Overview

The ERP AI Platform is a multi-tenant SaaS built as a Gradle multi-module monolith with hexagonal boundaries:

- **Platform layer** (`platform/identity`, `platform/tenant`, `platform/shared`, `platform/gateway`, `platform/monolith`) – authentication, tenant/company/branch identity, permissions, shared numbering/utilities.
- **Business modules** (`business/{finance,hr,sales,procurement,inventory,manufacturing,pos,reports}`) – domain entities, application services, infrastructure (JPA), REST interfaces.
- **AI / Integration modules** (`ai/*`, `integration/*`) – agents, pipelines, messaging, external adapters.
- **Libraries** (`libraries/common-*`) – tenancy, security, validation, events, observability.
- **Frontend** (`frontend/`) – React + Redux Toolkit + RTK Query, Axios.
- **Infrastructure** – Postgres (Flyway), Kafka, Keycloak, MinIO, Docker/K8s.

Scoping is three-level: **Tenant → Company → Branch**. `TenantContext` and `BranchContext` (thread-locals in `libraries/common-core`) carry the active scope per request. The identity module owns the `branches` table and branch access rules.

## 2. Branch Implementation – What Exists

### Backend
- `Branch` entity + `BranchController` / `BranchService` (CRUD, activate/deactivate, my-branches).
- `BranchFilter` (`platform/identity/.../filter/BranchFilter.java`) reads `X-Branch-Id` header, validates via `BranchAccessEvaluator`, sets `BranchContext`.
- `CurrentBranchProvider` exposes `getCurrentBranchId()` / `getRequiredBranchId()` / `getCurrentBranchIdOrNull()`.
- `BranchScopeResolver` resolves read-branch filter (selected → all-access bypass → user primary branch).
- `BranchPermissions` constants (`BRANCH_VIEW`, `BRANCH_CREATE`, …).
- Domain entities across modules carry `branch_id` (sales, procurement, finance, inventory warehouses, POS, reports) and most services accept `branchId` parameters.
- Document numbering is branch-aware: `DocumentNumberConfig`/`DocumentNumberAllocation` keyed by `(tenant, company, branch, documentType)`; `SalesDocumentNumberService` and `PosDocumentNumberService` build period keys including branch.
- Finance is heavily branch-scoped: branch till accounts, branch-filtered trial balance / P&L / balance sheet / cash flow / aging / GL.
- Inter-branch stock transfers publish events with source/destination branch ids.

### Frontend
- `BranchContext` (React context) + `branch.slice` (Redux) both hold active branch selection, persisted in `localStorage` under different keys.
- `BranchSwitcher` component (display + clear only).
- `branch.service.ts` (RTK Query) for branch CRUD and `my` branches.
- Most DTOs/services carry `branchId`.

### Database
- `V3__create_branch_table.sql` creates `branches`.
- `V61__add_ward_no_to_branches.sql` adds `ward_no`.
- Flyway smoke test covers identity migrations.

## 3. Gaps & Missing Branch Implementation

### G1. Frontend never sends `X-Branch-Id` (Critical)
`interceptors.ts` attaches `X-Company-Id` and `X-Fiscal-Year-Id` but **not** `X-Branch-Id`. Therefore `BranchFilter` never sees a branch from browser traffic; `BranchContext` stays null on the backend. All branch-dependent writes that rely on `getRequiredBranchId()` will fail (400 `MISSING_BRANCH_CONTEXT`), and reads fall back to primary/all-branch logic inconsistently.

### G2. Duplicate, unsynchronized branch state (High)
Two parallel stores: `frontend/src/contexts/BranchContext.tsx` (key `erp.selectedBranchId`) and `frontend/src/store/slices/branch.slice.ts` (key `erpai.activeBranchSelection`). `BranchSwitcher` uses the React context and only clears; the Redux slice is what most of the app uses. No single source of truth; switching in one does not update the other.

### G3. Branch switcher has no selection capability (Medium)
`branch-switcher.tsx` only displays the current branch and a "Clear" button. There is no dropdown to pick from `availableBranches`, so users cannot actually switch branches from the UI (must clear and rely on backend primary branch).

### G4. Backend does not enforce branch access on body-supplied `branchId` (Critical / Security)
Business services (sales, procurement, finance, inventory) accept `branchId` from request bodies/query params and use it directly. `BranchAccessEvaluator` only validates the `X-Branch-Id` header. A user can pass an arbitrary `branchId` in a payload and read/write another branch's data (IDOR). `BranchScopeResolver` exists but is **unused** anywhere.

### G5. Read scoping not applied consistently (High)
List endpoints accept optional `branchId` query param; when null, no filtering is applied even for branch-scoped users. `BranchScopeResolver.resolveReadBranchId()` (which falls back to the user's primary branch) is never invoked, so a branch-scoped user with "All branches" selected sees all branches' rows.

### G6. Inconsistent branch propagation in events/finance (Medium)
`FinanceEventListener` resolves cash accounts by `branchId` from events; if an event carries null branchId, it falls back to company-level cash account. Some flows (stock adjustments, deliveries) may not populate branchId consistently. Inter-branch transfer handling creates two vouchers (source/destination) but there is no reconciliation/rollback if the second fails.

### G7. Missing branch coverage in some modules (Medium)
- `business/reports` accepts `branchId` param but queries raw SQL `branch_id` columns; if underlying tables lack the column or index, runtime failures. Needs verification per table.
- `platform/tenant` `Unit` entity shares table name `units` with `business/inventory` `Unit` (duplicate table name collision) – branch scoping ambiguous.
- `document_sequences` table name duplicated across platform/shared, sales, pos, procurement – branch-scoped sequences may collide.

### G8. No branch-level data isolation tests for most modules (Medium)
Only finance has branch-filtered tests. Sales/procurement/pos/inventory lack tests verifying that a user in branch A cannot see branch B's documents.

### G9. Frontend branch selection not restored per company (Low)
`branch.slice` persists a single `erpai.activeBranchSelection` regardless of company; switching companies can resurrect a previous company's branch id. Comment claims per-company keying but implementation uses a single key.

### G10. Ward number / address fields (Low)
`V61` adds `ward_no` to branches, but frontend `Branch` interface and forms may not expose `wardNo`, and reports that print branch address may not include it. Needs UI + DTO alignment.

## 4. Recommended Actions (Prioritized)

1. **Propagate branch in frontend interceptor**: read active branch from `erpai.activeBranchSelection` (or unify key) and set `X-Branch-Id` header in `interceptors.ts`. (Fixes G1)
2. **Unify branch state**: remove `BranchContext` React context in favor of Redux `branch.slice`, or make `BranchContext` a thin wrapper over Redux; single storage key. (G2)
3. **Implement branch selector dropdown** in `BranchSwitcher` using `availableBranches` from Redux. (G3)
4. **Backend enforcement**: in each service, validate any body/query `branchId` against `BranchAccessEvaluator` / user's assigned branches; prefer `CurrentBranchProvider.getRequiredBranchId()` for writes when header present. (G4)
5. **Apply `BranchScopeResolver`** in list/query services for default read scoping; inject it into sales/procurement/pos/inventory/finance controllers. (G5)
6. **Add branch-isolation integration tests** for sales, procurement, pos, inventory. (G8)
7. **Resolve duplicate table names** (`units`, `document_sequences`) by namespacing or sharing entities. (G7)
8. **Align ward_no** across DTOs, frontend forms, and report templates. (G10)
9. **Make inter-branch transfer voucher posting transactional** (single transaction or compensating action). (G6)

## 5. Conclusion

Branch scoping is well-modeled in the domain and finance layers, but the **end-to-end wiring is incomplete**: the frontend does not transmit the selected branch, the backend does not enforce or default-scope it, and the UI cannot actually switch branches. Closing G1–G5 will make branch isolation functional and secure; G6–G10 are hardening and consistency work.
