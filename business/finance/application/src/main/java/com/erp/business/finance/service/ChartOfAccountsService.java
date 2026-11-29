package com.erp.business.finance.service;

import com.erp.business.finance.dto.AccountGroupResponse;
import com.erp.business.finance.dto.AccountResponse;
import com.erp.business.finance.dto.CreateAccountGroupRequest;
import com.erp.business.finance.dto.CreateAccountRequest;
import com.erp.business.finance.dto.UpdateAccountRequest;

import java.util.List;

public interface ChartOfAccountsService {

    List<AccountGroupResponse> getTree(Long tenantId, Long companyId);

    List<AccountGroupResponse> getAllGroups(Long tenantId, Long companyId);

    List<AccountResponse> getAllAccounts(Long tenantId, Long companyId);

    AccountResponse getAccountById(Long tenantId, Long companyId, Long id);

    AccountResponse createAccount(Long tenantId, Long companyId, CreateAccountRequest request, String actor);

    AccountResponse updateAccount(Long tenantId, Long companyId, Long id, UpdateAccountRequest request, String actor);

    AccountGroupResponse createGroup(Long tenantId, Long companyId, CreateAccountGroupRequest request, String actor);

    void seedStandardNepalCoa(Long tenantId, Long companyId, String actor);

    void seedCoa(Long tenantId, Long companyId, CoaTemplateType templateType, String actor);

    AccountResponse createBranchTillAccount(Long tenantId, Long companyId, Long branchId, String branchCode, String branchName, String actor);
}

