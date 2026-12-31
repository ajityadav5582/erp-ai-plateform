package com.erp.business.hr.application;

import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
@RequiresModule("HR")
public class HrModuleContext {

    private BranchScopeGuard branchScopeGuard;

    public HrModuleContext() {
    }

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @RequiresPermission("HR_VIEW")
    public boolean isModuleActive() {
        return true;
    }
}

