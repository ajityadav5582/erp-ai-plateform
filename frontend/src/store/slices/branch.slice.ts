import { createAsyncThunk, createSlice, type PayloadAction } from "@reduxjs/toolkit";
import { axiosInstance } from "@/services/http-client";
import type { MyBranch } from "@/services/branch.service";

/**
 * Base localStorage key under which the active branch selection is persisted so
 * it survives page reloads and is restored by the app shell.
 */
export const ACTIVE_BRANCH_SELECTION_STORAGE_KEY = "erpai.activeBranchSelection";

/**
 * Returns the company-scoped localStorage key so switching companies never
 * resurrects another company's branch selection.
 */
export function branchSelectionStorageKey(companyId?: number | null): string {
  return companyId != null
    ? `${ACTIVE_BRANCH_SELECTION_STORAGE_KEY}.${companyId}`
    : ACTIVE_BRANCH_SELECTION_STORAGE_KEY;
}

/**
 * Shape of the active branch selection carried by the app shell header.
 *
 * The selected branch is chosen by the user in the topbar and is the
 * implicit context for branch-scoped operations. A {@code null} branch id is
 * never treated as "all branches" authorization; it simply means no branch is
 * selected and the user must choose an assigned branch.
 */
export interface BranchSelection {
  branchId: number | null;
  branchName: string | null;
}

/**
 * Pure auto-selection rule applied after the user's branches load.
 *
 * Rules (only ACTIVE branches for the active company are considered):
 *  1. Retain the current selection if it is still an ACTIVE branch of the same company.
 *  2. Otherwise select the primary ACTIVE branch.
 *  3. Otherwise select the Head Office ACTIVE branch.
 *  4. Otherwise, if exactly one ACTIVE branch exists, select it.
 *  5. Otherwise select nothing.
 *
 * Never returns a branch that is not in the supplied list, and never returns a
 * non-ACTIVE branch.
 */
export function computeBranchAutoSelection(
  currentBranchId: number | null,
  branches: MyBranch[],
  expectedCompanyId?: number | null
): BranchSelection {
  const active = branches.filter(
    (branch) =>
      branch.status === "ACTIVE" &&
      (expectedCompanyId == null || branch.companyId === expectedCompanyId)
  );
  if (active.length === 0) {
    return { branchId: null, branchName: null };
  }

  if (currentBranchId != null) {
    const retained = active.find((branch) => branch.id === currentBranchId);
    if (retained) {
      return { branchId: retained.id, branchName: retained.branchName };
    }
  }

  const primary = active.find((branch) => branch.isPrimary);
  if (primary) {
    return { branchId: primary.id, branchName: primary.branchName };
  }

  const headOffice = active.find((branch) => branch.isHeadOffice);
  if (headOffice) {
    return { branchId: headOffice.id, branchName: headOffice.branchName };
  }

  if (active.length === 1) {
    const only = active[0];
    if (only) {
      return { branchId: only.id, branchName: only.branchName };
    }
  }

  return { branchId: null, branchName: null };
}

const initialState: {
  /** Company id the current branch selection belongs to. */
  activeCompanyId: number | null;
  /** The currently selected branch id, or null when none is selected. */
  activeBranchId: number | null;
  /** The display name of the active branch, or null when none is selected. */
  activeBranchName: string | null;
  /** The branches the current user can switch to for the active company. */
  availableBranches: MyBranch[];
  /** True once the branch list has been fetched for the current company. */
  loaded: boolean;
  /** True while fetching the user's branches. */
  loading: boolean;
  /** Error message from the last fetch, or null. */
  error: string | null;
  /** requestId of the most recent fetch, used to discard stale responses. */
  latestRequestId: string | null;
} = {
  activeCompanyId: null,
  activeBranchId: null,
  activeBranchName: null,
  availableBranches: [],
  loaded: false,
  loading: false,
  error: null,
  latestRequestId: null,
};

export function readPersistedBranchSelection(companyId?: number | null): BranchSelection | null {
  if (typeof window === "undefined") return null;
  const key = branchSelectionStorageKey(companyId);
  try {
    const stored = window.localStorage.getItem(key);
    if (!stored) return null;
    const candidate = JSON.parse(stored) as Partial<BranchSelection>;
    if (typeof candidate.branchId !== "number" || !Number.isInteger(candidate.branchId) || candidate.branchId <= 0) {
      window.localStorage.removeItem(key);
      return null;
    }
    return {
      branchId: candidate.branchId,
      branchName: candidate.branchName ?? null,
    };
  } catch {
    window.localStorage.removeItem(key);
    return null;
  }
}

function clearAllPersistedBranchSelections(): void {
  if (typeof window === "undefined") return;
  try {
    const keysToRemove: string[] = [];
    if (typeof window.localStorage.key === "function") {
      for (let i = 0; i < window.localStorage.length; i++) {
        const key = window.localStorage.key(i);
        if (
          key &&
          (key === ACTIVE_BRANCH_SELECTION_STORAGE_KEY ||
            key.startsWith(`${ACTIVE_BRANCH_SELECTION_STORAGE_KEY}.`))
        ) {
          keysToRemove.push(key);
        }
      }
    }
    for (const key of keysToRemove) {
      window.localStorage.removeItem(key);
    }
    window.localStorage.removeItem(ACTIVE_BRANCH_SELECTION_STORAGE_KEY);
  } catch {
    // Ignore storage errors (private mode / quota / restricted environment).
  }
}

function persistSelection(selection: BranchSelection, companyId?: number | null): void {
  if (typeof window === "undefined") return;
  const key = branchSelectionStorageKey(companyId);
  if (selection.branchId == null) {
    window.localStorage.removeItem(key);
    return;
  }
  window.localStorage.setItem(
    key,
    JSON.stringify({
      branchId: selection.branchId,
      branchName: selection.branchName,
    })
  );
}

/**
 * Fetches the branches assigned to the current user for the active company.
 *
 * Uses the {@code GET /identity/branches/my} endpoint exposed by the backend
 * {@code BranchController}.
 */
export const fetchMyBranches = createAsyncThunk<
  MyBranch[],
  number | undefined,
  { rejectValue: string }
>("branch/fetchMyBranches", async (_companyId, { rejectWithValue }) => {
  try {
    const response = await axiosInstance.get<MyBranch[]>("/identity/branches/my");
    return response.data ?? [];
  } catch (err) {
    const message =
      (err as { response?: { data?: { message?: string } } })?.response?.data
        ?.message ?? "Failed to load branches.";
    return rejectWithValue(message);
  }
});

/**
 * Slice holding the active branch context for the app shell.
 *
 * The active branch id is persisted in localStorage keyed by company so that
 * switching companies does not resurrect the previous company's selection.
 */
const branchSlice = createSlice({
  name: "branch",
  initialState,
  reducers: {
    /**
     * Persist a branch selection (called by the topbar switcher and by the
     * app shell on company switch).
     */
    setBranchSelection: (
      state,
      action: PayloadAction<BranchSelection & { companyId?: number | null }>
    ) => {
      const companyId = action.payload.companyId ?? state.activeCompanyId;
      state.activeCompanyId = companyId ?? null;
      state.activeBranchId = action.payload.branchId;
      state.activeBranchName = action.payload.branchName;
      if (companyId != null && action.payload.branchId != null) {
        state.loaded = true;
      }
      persistSelection(
        { branchId: action.payload.branchId, branchName: action.payload.branchName },
        companyId
      );
    },

    /**
     * Restore the persisted selection from localStorage (called on app load
     * and after a company switch before fetching branches).
     */
    restoreBranchSelection: (state, action: PayloadAction<number | null | undefined>) => {
      const companyId = action.payload ?? state.activeCompanyId;
      state.activeCompanyId = companyId ?? null;
      const candidate = readPersistedBranchSelection(companyId);
      if (candidate) {
        state.activeBranchId = candidate.branchId;
        state.activeBranchName = candidate.branchName;
      } else {
        state.activeBranchId = null;
        state.activeBranchName = null;
      }
    },

    /** Reset in-memory branch state when switching company/fiscal year without erasing persisted per-company choices. */
    resetBranchState: (state) => {
      state.activeCompanyId = null;
      state.activeBranchId = null;
      state.activeBranchName = null;
      state.availableBranches = [];
      state.loaded = false;
      state.error = null;
    },

    /** Clear the selected branch without regressing `loaded` back to false. */
    clearBranchSelection: (state) => {
      const companyId = state.activeCompanyId;
      state.activeBranchId = null;
      state.activeBranchName = null;
      state.error = null;
      if (typeof window !== "undefined") {
        window.localStorage.removeItem(branchSelectionStorageKey(companyId));
        window.localStorage.removeItem(ACTIVE_BRANCH_SELECTION_STORAGE_KEY);
      }
    },

    /** Full session wipe used on logout or unauthenticated cleanup. */
    wipeBranchSession: () => {
      clearAllPersistedBranchSelections();
      return { ...initialState };
    },
  },
  extraReducers: (builder) => {
    builder
      .addCase(fetchMyBranches.pending, (state, action) => {
        // Do not clobber loaded state when refetching the same company
        // (prevents loaded from bouncing false->true->false during rapid switches).
        const sameCompanyAlreadyLoaded =
          state.loaded &&
          state.activeCompanyId != null &&
          action.meta.arg !== undefined &&
          String(state.activeCompanyId) === String(action.meta.arg);
        if (!sameCompanyAlreadyLoaded) {
          if (action.meta.arg !== undefined) {
            if (
              state.activeCompanyId != null &&
              String(state.activeCompanyId) !== String(action.meta.arg)
            ) {
              state.activeBranchId = null;
              state.activeBranchName = null;
              state.availableBranches = [];
              state.loaded = false;
            }
            state.activeCompanyId = action.meta.arg;
          }
          state.loading = true;
          state.error = null;
          state.latestRequestId = action.meta.requestId;
        }
      })
      .addCase(fetchMyBranches.fulfilled, (state, action) => {
        // Discard stale responses from a previous company/selection.
        if (action.meta.requestId !== state.latestRequestId) {
          return;
        }
        const companyId = action.meta.arg ?? state.activeCompanyId;
        state.activeCompanyId = companyId ?? null;
        state.availableBranches = action.payload;
        state.loaded = true;
        state.loading = false;
        state.error = null;

        const candidateId =
          state.activeBranchId ?? readPersistedBranchSelection(companyId)?.branchId ?? null;
        const selection = computeBranchAutoSelection(
          candidateId,
          action.payload,
          companyId
        );
        state.activeBranchId = selection.branchId;
        state.activeBranchName = selection.branchName;
        persistSelection(selection, companyId);
      })
      .addCase(fetchMyBranches.rejected, (state, action) => {
        if (action.meta.requestId !== state.latestRequestId) {
          return;
        }
        state.loaded = true;
        state.loading = false;
        state.error = action.payload ?? "Failed to load branches.";
      });
  },
});

export const {
  setBranchSelection,
  restoreBranchSelection,
  resetBranchState,
  clearBranchSelection,
  wipeBranchSession,
} = branchSlice.actions;

export default branchSlice.reducer;