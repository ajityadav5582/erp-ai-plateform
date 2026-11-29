import React from 'react';
import { useBranch } from '../../contexts/BranchContext';

export function BranchSwitcher() {
  const { branch, clearBranch } = useBranch();

  return (
    <div className="flex items-center gap-2 text-sm">
      <span className="text-muted-foreground">Branch:</span>
      <span className="font-medium">{branch ? branch.branchName : 'All branches'}</span>
      {branch && (
        <button
          type="button"
          className="text-xs text-primary underline"
          onClick={clearBranch}
        >
          Clear
        </button>
      )}
    </div>
  );
}
