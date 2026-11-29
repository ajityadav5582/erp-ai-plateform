import React, { createContext, useContext, useState, useCallback, ReactNode } from 'react';

export interface Branch {
  id: number;
  branchCode: string;
  branchName: string;
}

interface BranchContextValue {
  branchId: number | null;
  branch: Branch | null;
  setBranch: (branch: Branch | null) => void;
  clearBranch: () => void;
}

const BranchContext = createContext<BranchContextValue | undefined>(undefined);

const STORAGE_KEY = 'erp.selectedBranchId';

export function BranchProvider({ children }: { children: ReactNode }) {
  const [branch, setBranchState] = useState<Branch | null>(() => {
    const stored = localStorage.getItem(STORAGE_KEY);
    if (stored) {
      try {
        return JSON.parse(stored);
      } catch {
        return null;
      }
    }
    return null;
  });

  const setBranch = useCallback((b: Branch | null) => {
    setBranchState(b);
    if (b) {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(b));
    } else {
      localStorage.removeItem(STORAGE_KEY);
    }
  }, []);

  const clearBranch = useCallback(() => setBranch(null), [setBranch]);

  return (
    <BranchContext.Provider value={{ branchId: branch?.id ?? null, branch, setBranch, clearBranch }}>
      {children}
    </BranchContext.Provider>
  );
}

export function useBranch(): BranchContextValue {
  const ctx = useContext(BranchContext);
  if (!ctx) {
    throw new Error('useBranch must be used within a BranchProvider');
  }
  return ctx;
}
