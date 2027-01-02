import {
  ACTIVE_BRANCH_SELECTION_STORAGE_KEY,
  branchSelectionStorageKey,
  computeBranchAutoSelection,
} from "./branch.slice";
import type { MyBranch } from "@/services/branch.service";

function assert(condition: boolean, message: string): void {
  if (!condition) throw new Error(message);
}

function branch(
  id: number,
  status: "ACTIVE" | "INACTIVE",
  isPrimary: boolean
): MyBranch {
  return {
    id,
    companyId: 100,
    branchCode: `B${id}`,
    branchName: `Branch ${id}`,
    status,
    isHeadOffice: id === 1,
    isPrimary,
  };
}

// 1. Existing valid selection retained.
{
  const branches = [branch(1, "ACTIVE", true), branch(2, "ACTIVE", false)];
  const sel = computeBranchAutoSelection(2, branches);
  assert(sel.branchId === 2, "valid selection should be retained");
}

// 2. Invalid/stale selection replaced by primary.
{
  const branches = [branch(1, "ACTIVE", true), branch(2, "ACTIVE", false)];
  const sel = computeBranchAutoSelection(99, branches);
  assert(sel.branchId === 1, "stale selection should fall back to primary");
}

// 3. Primary branch auto-selected when nothing selected.
{
  const branches = [branch(1, "ACTIVE", false), branch(2, "ACTIVE", true)];
  const sel = computeBranchAutoSelection(null, branches);
  assert(sel.branchId === 2, "primary branch should be auto-selected");
}

// 4. Single ACTIVE branch auto-selected (no primary).
{
  const branches = [branch(5, "ACTIVE", false)];
  const sel = computeBranchAutoSelection(null, branches);
  assert(sel.branchId === 5, "single active branch should be auto-selected");
}

// 5. Multiple branches without primary or head office require explicit selection.
{
  const branches = [branch(2, "ACTIVE", false), branch(3, "ACTIVE", false)];
  const sel = computeBranchAutoSelection(null, branches);
  assert(sel.branchId === null, "multiple branches without primary or HO select nothing");
}

// 5b. Multiple branches without primary fall back to Head Office (Tenant Admin case).
{
  const branches = [branch(1, "ACTIVE", false), branch(2, "ACTIVE", false)];
  const sel = computeBranchAutoSelection(null, branches);
  assert(sel.branchId === 1, "head office branch should be auto-selected when no primary exists");
}

// 5c. Retained branch from another company is discarded in favor of new company's Head Office.
{
  const companyBBranches: MyBranch[] = [
    { ...branch(10, "ACTIVE", false), companyId: 200, isHeadOffice: true },
    { ...branch(11, "ACTIVE", false), companyId: 200, isHeadOffice: false },
  ];
  const sel = computeBranchAutoSelection(1, companyBBranches, 200);
  assert(sel.branchId === 10, "stale branch from another company should fall back to new company HO");
}

// 6. INACTIVE branches are never auto-selected.
{
  const branches = [branch(1, "INACTIVE", true), branch(2, "INACTIVE", false)];
  const sel = computeBranchAutoSelection(null, branches);
  assert(sel.branchId === null, "inactive branches are never selected");
}
{
  // A single INACTIVE branch must not be selected.
  const branches = [branch(3, "INACTIVE", false)];
  const sel = computeBranchAutoSelection(null, branches);
  assert(sel.branchId === null, "single inactive branch is not selected");
}

// 7. Empty branch list selects nothing.
{
  const sel = computeBranchAutoSelection(null, []);
  assert(sel.branchId === null, "empty list selects nothing");
}

// 8. A persisted selection pointing to an INACTIVE branch is not retained.
{
  const branches = [branch(1, "ACTIVE", false), branch(2, "INACTIVE", true)];
  const sel = computeBranchAutoSelection(2, branches);
  assert(sel.branchId === 1, "inactive persisted selection is replaced");
}

// 9. Per-company storage keys isolate persisted branch choices across companies.
{
  assert(
    branchSelectionStorageKey(101) === `${ACTIVE_BRANCH_SELECTION_STORAGE_KEY}.101`,
    "company 101 should have its own storage key"
  );
  assert(
    branchSelectionStorageKey(202) !== branchSelectionStorageKey(101),
    "different companies must not collide in localStorage"
  );
  assert(
    branchSelectionStorageKey(null) === ACTIVE_BRANCH_SELECTION_STORAGE_KEY,
    "null company falls back to base storage key"
  );
}
