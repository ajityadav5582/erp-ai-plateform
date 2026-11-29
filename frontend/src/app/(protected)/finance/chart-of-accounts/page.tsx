"use client";

import * as React from "react";
import {
  FolderTree,
  Plus,
  Sparkles,
  ChevronRight,
  ChevronDown,
  Landmark,
  Coins,
  Edit2,
} from "lucide-react";
import {
  useGetCoaTreeQuery,
  useGetAccountGroupsQuery,
  useGetAccountsQuery,
  useCreateAccountGroupMutation,
  useCreateAccountMutation,
  useUpdateAccountMutation,
  useSeedNepalCoaMutation,
  type AccountGroupNode,
  type AccountItem,
  type AccountRootType,
  ACCOUNT_ROOT_TYPES,
  ROOT_TYPE_LABELS,
} from "@/services/finance.service";
import { ListPageHeader } from "@/components/common/list-page-header";
import { ListToolbar } from "@/components/common/list-toolbar";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardHeader, CardTitle, CardDescription } from "@/components/ui/card";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogFooter,
} from "@/components/ui/dialog";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Switch } from "@/components/ui/switch";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";

export default function ChartOfAccountsPage() {
  const [searchTerm, setSearchTerm] = React.useState("");
  const [selectedRootType, setSelectedRootType] = React.useState<string>("ALL");
  const [expandedGroupIds, setExpandedGroupIds] = React.useState<Set<number>>(new Set());

  // Modals
  const [createGroupOpen, setCreateGroupOpen] = React.useState(false);
  const [createAccountOpen, setCreateAccountOpen] = React.useState(false);
  const [editAccountOpen, setEditAccountOpen] = React.useState(false);
  const [selectedAccount, setSelectedAccount] = React.useState<AccountItem | null>(null);

  // Queries
  const { data: treeData, isLoading: treeLoading, isFetching: treeFetching, refetch: refetchTree } = useGetCoaTreeQuery();
  const { data: flatGroups } = useGetAccountGroupsQuery();
  const { data: flatAccounts } = useGetAccountsQuery();

  // Mutations
  const [seedNepalCoa, { isLoading: seeding }] = useSeedNepalCoaMutation();
  const [createGroup, { isLoading: creatingGroup }] = useCreateAccountGroupMutation();
  const [createAccount, { isLoading: creatingAccount }] = useCreateAccountMutation();
  const [updateAccount, { isLoading: updatingAccount }] = useUpdateAccountMutation();

  // Create Group Form
  const [groupForm, setGroupForm] = React.useState({
    code: "",
    name: "",
    nameNepali: "",
    rootType: "ASSET" as AccountRootType,
    parentId: undefined as number | undefined,
    description: "",
  });

  // Create Account Form
  const [accountForm, setAccountForm] = React.useState({
    code: "",
    name: "",
    nameNepali: "",
    groupId: undefined as number | undefined,
    currency: "NPR",
    isBankAccount: false,
    isCashAccount: false,
    openingBalanceDebit: 0,
    openingBalanceCredit: 0,
  });

  // Edit Account Form
  const [editForm, setEditForm] = React.useState({
    name: "",
    nameNepali: "",
    isBankAccount: false,
    isCashAccount: false,
    isActive: true,
  });

  // Expand all root groups by default when tree loads
  React.useEffect(() => {
    if (treeData && treeData.length > 0 && expandedGroupIds.size === 0) {
      const ids = new Set<number>();
      const addIds = (nodes: AccountGroupNode[]) => {
        nodes.forEach((n) => {
          ids.add(n.id);
          if (n.children && n.children.length > 0) addIds(n.children);
        });
      };
      addIds(treeData);
      setExpandedGroupIds(ids);
    }
  }, [treeData, expandedGroupIds.size]);

  const toggleGroup = (id: number) => {
    setExpandedGroupIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  };

  const handleSeedCoa = async () => {
    try {
      await seedNepalCoa().unwrap();
      toast.success("नेपाल मानक खाता सूची सफलतापूर्वक सिर्जना भयो (Standard Nepal COA seeded successfully)");
      refetchTree();
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to seed standard COA"));
    }
  };

  const handleCreateGroup = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!groupForm.code.trim() || !groupForm.name.trim()) {
      toast.error("Group code and name are required");
      return;
    }
    try {
      await createGroup({
        code: groupForm.code.trim(),
        name: groupForm.name.trim(),
        nameNepali: groupForm.nameNepali.trim() || undefined,
        rootType: groupForm.rootType,
        parentId: groupForm.parentId,
        description: groupForm.description.trim() || undefined,
      }).unwrap();
      toast.success("खाता समूह सफलतापूर्वक सिर्जना भयो (Account group created successfully)");
      setCreateGroupOpen(false);
      setGroupForm({
        code: "",
        name: "",
        nameNepali: "",
        rootType: "ASSET",
        parentId: undefined,
        description: "",
      });
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to create account group"));
    }
  };

  const handleCreateAccount = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!accountForm.code.trim() || !accountForm.name.trim() || !accountForm.groupId) {
      toast.error("खाता कोड, नाम र खाता समूह अनिवार्य छ (Account code, name, and group are required)");
      return;
    }
    if (!/^[A-Za-z0-9._-]+$/.test(accountForm.code.trim())) {
      toast.error("खाता कोडमा अक्षर, अंक, थोप्ला, वा हाइफन मात्र हुनुपर्छ (Code can only contain letters, numbers, dots, hyphens)");
      return;
    }
    try {
      await createAccount({
        code: accountForm.code.trim().toUpperCase(),
        name: accountForm.name.trim(),
        nameNepali: accountForm.nameNepali.trim() || undefined,
        groupId: accountForm.groupId,
        accountGroupId: accountForm.groupId,
        currency: accountForm.currency || "NPR",
        isBankAccount: accountForm.isBankAccount,
        isCashAccount: accountForm.isCashAccount,
        isBankOrCash: accountForm.isBankAccount || accountForm.isCashAccount,
        openingBalanceDebit: accountForm.openingBalanceDebit,
        openingBalanceCredit: accountForm.openingBalanceCredit,
      }).unwrap();
      toast.success("खाता सफलतापूर्वक सिर्जना भयो (Account created successfully)");
      setCreateAccountOpen(false);
      setAccountForm({
        code: "",
        name: "",
        nameNepali: "",
        groupId: undefined,
        currency: "NPR",
        isBankAccount: false,
        isCashAccount: false,
        openingBalanceDebit: 0,
        openingBalanceCredit: 0,
      });
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to create account"));
    }
  };

  const handleEditAccount = (account: AccountItem) => {
    setSelectedAccount(account);
    setEditForm({
      name: account.name,
      nameNepali: account.nameNepali ?? "",
      isBankAccount: Boolean(account.isBankAccount),
      isCashAccount: Boolean(account.isCashAccount),
      isActive: account.isActive,
    });
    setEditAccountOpen(true);
  };

  const handleUpdateAccount = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedAccount) return;
    if (!editForm.name.trim()) {
      toast.error("Account name is required");
      return;
    }
    try {
      await updateAccount({
        id: selectedAccount.id,
        body: {
          name: editForm.name.trim(),
          nameNepali: editForm.nameNepali.trim() || undefined,
          isBankAccount: editForm.isBankAccount,
          isCashAccount: editForm.isCashAccount,
          isActive: editForm.isActive,
        },
      }).unwrap();
      toast.success("खाता विवरण अद्यावधिक भयो (Account updated successfully)");
      setEditAccountOpen(false);
      setSelectedAccount(null);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to update account"));
    }
  };

  const filteredTree = React.useMemo(() => {
    if (!treeData) return [];

    const filterGroup = (node: AccountGroupNode): AccountGroupNode | null => {
      if (selectedRootType !== "ALL" && node.rootType !== selectedRootType) {
        return null;
      }

      const term = searchTerm.toLowerCase().trim();
      const matchesGroup =
        !term ||
        node.code.toLowerCase().includes(term) ||
        node.name.toLowerCase().includes(term) ||
        (node.nameNepali && node.nameNepali.toLowerCase().includes(term));

      const filteredChildren = (node.children || [])
        .map(filterGroup)
        .filter((n): n is AccountGroupNode => n !== null);

      const filteredAccounts = (node.accounts || []).filter((acc) => {
        if (!term) return true;
        return (
          acc.code.toLowerCase().includes(term) ||
          acc.name.toLowerCase().includes(term) ||
          (acc.nameNepali && acc.nameNepali.toLowerCase().includes(term))
        );
      });

      if (matchesGroup || filteredChildren.length > 0 || filteredAccounts.length > 0) {
        return {
          ...node,
          children: filteredChildren,
          accounts: filteredAccounts,
        };
      }
      return null;
    };

    return treeData
      .map(filterGroup)
      .filter((n): n is AccountGroupNode => n !== null);
  }, [treeData, selectedRootType, searchTerm]);

  const isEmptyCoa = !treeData || treeData.length === 0;

  // Render tree node recursively
  const renderNode = (node: AccountGroupNode) => {
    const isExpanded = expandedGroupIds.has(node.id);
    const hasChildren = (node.children && node.children.length > 0) || (node.accounts && node.accounts.length > 0);
    const indentPx = Math.min(node.level, 4) * 14;

    return (
      <div key={`group-${node.id}`} className="space-y-1">
        <div
          className={`flex flex-wrap sm:flex-nowrap items-center justify-between py-2 px-2.5 sm:px-3 rounded-md transition-colors gap-2 ${
            node.level === 0
              ? "bg-muted/70 font-semibold border-b"
              : "hover:bg-muted/40 font-medium"
          }`}
          style={{ paddingLeft: `${indentPx + 8}px` }}
        >
          <div className="flex items-center gap-1.5 sm:gap-2 min-w-0 flex-1">
            {hasChildren ? (
              <button
                type="button"
                onClick={() => toggleGroup(node.id)}
                className="p-1 hover:bg-muted rounded text-muted-foreground flex-shrink-0"
              >
                {isExpanded ? (
                  <ChevronDown className="h-4 w-4" />
                ) : (
                  <ChevronRight className="h-4 w-4" />
                )}
              </button>
            ) : (
              <div className="w-5 flex-shrink-0" />
            )}

            <span className="font-mono text-xs px-1.5 py-0.5 rounded bg-muted text-foreground border flex-shrink-0">
              {node.code}
            </span>
            <span className="text-xs sm:text-sm truncate">
              {node.name}
              {node.nameNepali && (
                <span className="ml-1 text-xs text-muted-foreground font-normal">
                  ({node.nameNepali})
                </span>
              )}
            </span>
          </div>

          <div className="flex items-center gap-1.5 sm:gap-2 flex-shrink-0 self-end sm:self-auto ml-auto">
            <Badge variant="outline" className="text-[10px] sm:text-xs font-normal">
              {ROOT_TYPE_LABELS[node.rootType] ?? node.rootType}
            </Badge>
            <Button
              variant="ghost"
              size="sm"
              className="h-7 text-xs px-2 text-primary hover:text-primary hover:bg-primary/10"
              onClick={() => {
                setAccountForm((prev) => ({
                  ...prev,
                  groupId: node.id,
                }));
                setCreateAccountOpen(true);
              }}
            >
              <Plus className="h-3 w-3 mr-1" />
              <span className="hidden sm:inline">नयाँ खाता</span> (Add)
            </Button>
          </div>
        </div>

        {isExpanded && (
          <div className="space-y-1">
            {node.children?.map(renderNode)}
            {node.accounts?.map((account) => {
              const accIndentPx = (Math.min(node.level + 1, 4)) * 14;
              return (
                <div
                  key={`acc-${account.id}`}
                  className="flex flex-wrap sm:flex-nowrap items-center justify-between py-1.5 px-2.5 sm:px-3 rounded-md hover:bg-muted/30 transition-colors gap-2"
                  style={{ paddingLeft: `${accIndentPx + 8}px` }}
                >
                  <div className="flex items-center gap-1.5 sm:gap-2 min-w-0 flex-1">
                    <div className="w-5 flex justify-center text-muted-foreground flex-shrink-0">
                      {account.isBankAccount ? (
                        <Landmark className="h-3.5 w-3.5 text-emerald-600 dark:text-emerald-400" />
                      ) : account.isCashAccount ? (
                        <Coins className="h-3.5 w-3.5 text-amber-600 dark:text-amber-400" />
                      ) : (
                        <span className="h-1.5 w-1.5 rounded-full bg-slate-400" />
                      )}
                    </div>
                    <span className="font-mono text-xs text-muted-foreground flex-shrink-0">
                      {account.code}
                    </span>
                    <span className="text-xs sm:text-sm font-normal text-foreground truncate">
                      {account.name}
                      {account.nameNepali && (
                        <span className="ml-1 text-xs text-muted-foreground">
                          ({account.nameNepali})
                        </span>
                      )}
                    </span>
                    {account.classification && (
                      <Badge variant="outline" className="hidden sm:inline-flex text-[10px] h-4 px-1 text-slate-600 bg-slate-50 dark:bg-slate-900 dark:text-slate-300">
                        {account.classification}
                      </Badge>
                    )}
                    {account.isSystemAccount && (
                      <Badge variant="secondary" className="text-[9px] h-4 px-1">
                        System
                      </Badge>
                    )}
                  </div>

                  <div className="flex items-center gap-2 flex-shrink-0 ml-auto">
                    <span className="text-[11px] font-mono text-muted-foreground">
                      {account.currency}
                    </span>
                    <Button
                      variant="ghost"
                      size="sm"
                      className="h-7 w-7 p-0"
                      onClick={() => handleEditAccount(account)}
                    >
                      <Edit2 className="h-3.5 w-3.5 text-muted-foreground" />
                    </Button>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>
    );
  };

  return (
    <div className="space-y-4 p-4 sm:p-6">
      {/* Header */}
      <ListPageHeader
        title="खाता सूची (Chart of Accounts)"
        description="5-tier hierarchical Chart of Accounts compliant with Nepal Financial Reporting Standards (NFRS)."
        count={flatAccounts?.length}
        countLabel="Accounts"
        actions={
          <div className="flex flex-wrap items-center gap-2">
            {isEmptyCoa && (
              <Button
                variant="default"
                size="sm"
                onClick={handleSeedCoa}
                disabled={seeding}
                className="bg-emerald-600 hover:bg-emerald-700 text-white h-9"
              >
                <Sparkles className="mr-1.5 h-4 w-4" />
                {seeding ? "सिर्जना हुँदैछ..." : "नेपाल मानक खाता सिर्जना गर्नुहोस्"}
              </Button>
            )}
            <Button
              variant="outline"
              size="sm"
              onClick={() => setCreateGroupOpen(true)}
              className="h-9"
            >
              <Plus className="mr-1.5 h-4 w-4" />
              समूह थप्नुहोस् (Group)
            </Button>
            <Button
              size="sm"
              onClick={() => setCreateAccountOpen(true)}
              className="h-9 bg-primary hover:bg-primary/90"
            >
              <Plus className="mr-1.5 h-4 w-4" />
              खाता थप्नुहोस् (Account)
            </Button>
          </div>
        }
      />

      {/* Standard ListToolbar */}
      <ListToolbar
        searchValue={searchTerm}
        onSearchChange={setSearchTerm}
        searchPlaceholder="खाता वा कोड खोज्नुहोस्..."
        isFetching={treeFetching}
        onRefresh={refetchTree}
      >
        <div className="flex flex-wrap items-center gap-1.5">
          <Button
            variant={selectedRootType === "ALL" ? "default" : "outline"}
            size="sm"
            className="h-8 text-xs px-2.5"
            onClick={() => setSelectedRootType("ALL")}
          >
            सबै (All)
          </Button>
          {ACCOUNT_ROOT_TYPES.map((type) => (
            <Button
              key={type}
              variant={selectedRootType === type ? "default" : "outline"}
              size="sm"
              className="h-8 text-xs px-2.5"
              onClick={() => setSelectedRootType(type)}
            >
              {ROOT_TYPE_LABELS[type]}
            </Button>
          ))}
        </div>
      </ListToolbar>

      {/* Main Tree Card */}
      <Card className="shadow-sm border">
        <CardHeader className="border-b bg-muted/20 p-4 pb-3">
          <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
            <div>
              <CardTitle className="text-sm font-semibold flex items-center gap-2">
                <FolderTree className="h-4 w-4 text-primary" />
                खाता संरचना (Hierarchical Accounts Tree)
              </CardTitle>
              <CardDescription className="text-xs mt-0.5">
                Total {flatAccounts?.length ?? 0} leaf accounts across {flatGroups?.length ?? 0} groups
              </CardDescription>
            </div>
            <div className="flex items-center gap-2 self-start sm:self-auto">
              <Button
                variant="outline"
                size="sm"
                className="h-7 text-xs px-2.5"
                onClick={() => {
                  const ids = new Set<number>();
                  const collect = (nodes: AccountGroupNode[]) => {
                    nodes.forEach((n) => {
                      ids.add(n.id);
                      if (n.children) collect(n.children);
                    });
                  };
                  if (treeData) collect(treeData);
                  setExpandedGroupIds(ids);
                }}
              >
                Expand All
              </Button>
              <Button
                variant="outline"
                size="sm"
                className="h-7 text-xs px-2.5"
                onClick={() => setExpandedGroupIds(new Set())}
              >
                Collapse All
              </Button>
            </div>
          </div>
        </CardHeader>
        <CardContent className="p-3 sm:p-4">
          {treeLoading ? (
            <div className="py-12 text-center text-sm text-muted-foreground animate-pulse">
              खाता सूची लोड हुँदैछ (Loading Chart of Accounts)...
            </div>
          ) : isEmptyCoa ? (
            <div className="py-16 text-center space-y-4">
              <FolderTree className="h-12 w-12 text-muted-foreground mx-auto stroke-1" />
              <div className="space-y-1">
                <h3 className="text-base font-semibold">कुनै खाता सूची फेला परेन (No Chart of Accounts)</h3>
                <p className="text-sm text-muted-foreground max-w-md mx-auto">
                  Click below to instantly initialize a standard Nepalese Chart of Accounts with Assets, Liabilities, Equity, Revenue, and Expense groups.
                </p>
              </div>
              <Button
                onClick={handleSeedCoa}
                disabled={seeding}
                className="bg-emerald-600 hover:bg-emerald-700 text-white"
              >
                <Sparkles className="mr-2 h-4 w-4" />
                {seeding ? "सिर्जना हुँदैछ..." : "नेपाल मानक खाता सिर्जना गर्नुहोस् (Seed Standard Nepal COA)"}
              </Button>
            </div>
          ) : filteredTree.length === 0 ? (
            <div className="py-12 text-center text-sm text-muted-foreground">
              कुनै नतिजा फेला परेन (No matching accounts found for search filter).
            </div>
          ) : (
            <div className="space-y-1">{filteredTree.map(renderNode)}</div>
          )}
        </CardContent>
      </Card>

      {/* Add Group Modal */}
      <Dialog open={createGroupOpen} onOpenChange={setCreateGroupOpen}>
        <DialogContent className="max-w-md sm:max-w-lg">
          <form onSubmit={handleCreateGroup}>
            <DialogHeader>
              <DialogTitle>नयाँ खाता समूह थप्नुहोस् (Add Account Group)</DialogTitle>
            </DialogHeader>
            <div className="space-y-4 py-4">
              <div className="space-y-2">
                <Label className="text-xs sm:text-sm font-medium">मूल प्रकार (Root Type) *</Label>
                <Select
                  value={groupForm.rootType}
                  onValueChange={(val: AccountRootType) =>
                    setGroupForm((prev) => ({ ...prev, rootType: val }))
                  }
                >
                  <SelectTrigger className="h-9 text-xs sm:text-sm">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {ACCOUNT_ROOT_TYPES.map((type) => (
                      <SelectItem key={type} value={type}>
                        {ROOT_TYPE_LABELS[type]}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-2">
                <Label className="text-xs sm:text-sm font-medium">माथिल्लो समूह (Parent Group)</Label>
                <Select
                  value={groupForm.parentId ? String(groupForm.parentId) : "NONE"}
                  onValueChange={(val) =>
                    setGroupForm((prev) => ({
                      ...prev,
                      parentId: val === "NONE" ? undefined : Number(val),
                    }))
                  }
                >
                  <SelectTrigger className="h-9 text-xs sm:text-sm">
                    <SelectValue placeholder="मूल समूह (No Parent - Root Level)" />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="NONE">मूल समूह (No Parent - Root Level)</SelectItem>
                    {flatGroups
                      ?.filter((g) => g.rootType === groupForm.rootType)
                      .map((g) => (
                        <SelectItem key={g.id} value={String(g.id)}>
                          {g.code} - {g.name}
                        </SelectItem>
                      ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div className="space-y-2">
                  <Label className="text-xs sm:text-sm font-medium">समूह कोड (Code) *</Label>
                  <Input
                    placeholder="उदा. 1100"
                    value={groupForm.code}
                    onChange={(e) =>
                      setGroupForm((prev) => ({ ...prev, code: e.target.value }))
                    }
                    required
                    className="h-9 text-xs sm:text-sm"
                  />
                </div>
                <div className="space-y-2">
                  <Label className="text-xs sm:text-sm font-medium">समूहको नाम (English Name) *</Label>
                  <Input
                    placeholder="उदा. Current Assets"
                    value={groupForm.name}
                    onChange={(e) =>
                      setGroupForm((prev) => ({ ...prev, name: e.target.value }))
                    }
                    required
                    className="h-9 text-xs sm:text-sm"
                  />
                </div>
              </div>

              <div className="space-y-2">
                <Label className="text-xs sm:text-sm font-medium">नेपाली नाम (Nepali Name)</Label>
                <Input
                  placeholder="उदा. चालु सम्पत्ति"
                  value={groupForm.nameNepali}
                  onChange={(e) =>
                    setGroupForm((prev) => ({ ...prev, nameNepali: e.target.value }))
                  }
                  className="h-9 text-xs sm:text-sm"
                />
              </div>

              <div className="space-y-2">
                <Label className="text-xs sm:text-sm font-medium">विवरण (Description)</Label>
                <Input
                  placeholder="ऐच्छिक विवरण (Optional description)"
                  value={groupForm.description}
                  onChange={(e) =>
                    setGroupForm((prev) => ({ ...prev, description: e.target.value }))
                  }
                  className="h-9 text-xs sm:text-sm"
                />
              </div>
            </div>
            <DialogFooter className="flex flex-col sm:flex-row gap-2">
              <Button type="button" variant="outline" onClick={() => setCreateGroupOpen(false)}>
                रद्द गर्नुहोस् (Cancel)
              </Button>
              <Button type="submit" disabled={creatingGroup}>
                {creatingGroup ? "सुरक्षित हुँदैछ..." : "सुरक्षित गर्नुहोस् (Save Group)"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* Add Account Modal */}
      <Dialog open={createAccountOpen} onOpenChange={setCreateAccountOpen}>
        <DialogContent className="max-w-md sm:max-w-lg">
          <form onSubmit={handleCreateAccount}>
            <DialogHeader>
              <DialogTitle>नयाँ खाता थप्नुहोस् (Add New Account)</DialogTitle>
            </DialogHeader>
            <div className="space-y-4 py-4">
              <div className="space-y-2">
                <Label className="text-xs sm:text-sm font-medium">खाता समूह (Account Group) *</Label>
                <Select
                  value={accountForm.groupId ? String(accountForm.groupId) : ""}
                  onValueChange={(val) =>
                    setAccountForm((prev) => ({ ...prev, groupId: Number(val) }))
                  }
                >
                  <SelectTrigger className="h-9 text-xs sm:text-sm">
                    <SelectValue placeholder="समूह छान्नुहोस् (Select Group)" />
                  </SelectTrigger>
                  <SelectContent className="max-h-60">
                    {flatGroups?.map((g) => (
                      <SelectItem key={g.id} value={String(g.id)}>
                        {g.code} - {g.name} ({ROOT_TYPE_LABELS[g.rootType]})
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div className="space-y-2">
                  <Label className="text-xs sm:text-sm font-medium">खाता कोड (Code) *</Label>
                  <Input
                    placeholder="उदा. 1111"
                    value={accountForm.code}
                    onChange={(e) =>
                      setAccountForm((prev) => ({ ...prev, code: e.target.value }))
                    }
                    required
                    className="h-9 text-xs sm:text-sm font-mono"
                  />
                </div>
                <div className="space-y-2">
                  <Label className="text-xs sm:text-sm font-medium">खाता नाम (English Name) *</Label>
                  <Input
                    placeholder="उदा. Petty Cash"
                    value={accountForm.name}
                    onChange={(e) =>
                      setAccountForm((prev) => ({ ...prev, name: e.target.value }))
                    }
                    required
                    className="h-9 text-xs sm:text-sm"
                  />
                </div>
              </div>

              <div className="space-y-2">
                <Label className="text-xs sm:text-sm font-medium">नेपाली नाम (Nepali Name)</Label>
                <Input
                  placeholder="उदा. खुद्रा नगद कोष"
                  value={accountForm.nameNepali}
                  onChange={(e) =>
                    setAccountForm((prev) => ({ ...prev, nameNepali: e.target.value }))
                  }
                  className="h-9 text-xs sm:text-sm"
                />
              </div>

              <div className="flex items-center justify-between p-3 border rounded-lg bg-muted/20">
                <div className="space-y-0.5">
                  <Label className="text-xs sm:text-sm font-medium">बैंक खाता हो? (Is Bank Account)</Label>
                  <p className="text-[11px] text-muted-foreground">Select if this account represents a bank ledger</p>
                </div>
                <Switch
                  checked={accountForm.isBankAccount}
                  onCheckedChange={(checked) =>
                    setAccountForm((prev) => ({
                      ...prev,
                      isBankAccount: checked,
                      isCashAccount: checked ? false : prev.isCashAccount,
                    }))
                  }
                />
              </div>

              <div className="flex items-center justify-between p-3 border rounded-lg bg-muted/20">
                <div className="space-y-0.5">
                  <Label className="text-xs sm:text-sm font-medium">नगद खाता हो? (Is Cash Account)</Label>
                  <p className="text-[11px] text-muted-foreground">Select if this account represents cash in hand/till</p>
                </div>
                <Switch
                  checked={accountForm.isCashAccount}
                  onCheckedChange={(checked) =>
                    setAccountForm((prev) => ({
                      ...prev,
                      isCashAccount: checked,
                      isBankAccount: checked ? false : prev.isBankAccount,
                    }))
                  }
                />
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div className="space-y-2">
                  <Label className="text-xs sm:text-sm font-medium">सुरुवाती डेबिट (Opening Dr)</Label>
                  <Input
                    type="number"
                    step="0.01"
                    min="0"
                    value={accountForm.openingBalanceDebit}
                    onChange={(e) =>
                      setAccountForm((prev) => ({
                        ...prev,
                        openingBalanceDebit: parseFloat(e.target.value) || 0,
                      }))
                    }
                    className="h-9 text-xs sm:text-sm font-mono"
                  />
                </div>
                <div className="space-y-2">
                  <Label className="text-xs sm:text-sm font-medium">सुरुवाती क्रेडिट (Opening Cr)</Label>
                  <Input
                    type="number"
                    step="0.01"
                    min="0"
                    value={accountForm.openingBalanceCredit}
                    onChange={(e) =>
                      setAccountForm((prev) => ({
                        ...prev,
                        openingBalanceCredit: parseFloat(e.target.value) || 0,
                      }))
                    }
                    className="h-9 text-xs sm:text-sm font-mono"
                  />
                </div>
              </div>
            </div>
            <DialogFooter className="flex flex-col sm:flex-row gap-2">
              <Button type="button" variant="outline" onClick={() => setCreateAccountOpen(false)}>
                रद्द गर्नुहोस् (Cancel)
              </Button>
              <Button type="submit" disabled={creatingAccount}>
                {creatingAccount ? "सुरक्षित हुँदैछ..." : "सुरक्षित गर्नुहोस् (Save Account)"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* Edit Account Modal */}
      <Dialog open={editAccountOpen} onOpenChange={setEditAccountOpen}>
        <DialogContent className="max-w-md sm:max-w-lg">
          <form onSubmit={handleUpdateAccount}>
            <DialogHeader>
              <DialogTitle>खाता अद्यावधिक गर्नुहोस् (Edit Account)</DialogTitle>
            </DialogHeader>
            <div className="space-y-4 py-4">
              <div className="space-y-2">
                <Label className="text-xs sm:text-sm font-medium">खाता नाम (English Name) *</Label>
                <Input
                  value={editForm.name}
                  onChange={(e) =>
                    setEditForm((prev) => ({ ...prev, name: e.target.value }))
                  }
                  required
                  className="h-9 text-xs sm:text-sm"
                />
              </div>

              <div className="space-y-2">
                <Label className="text-xs sm:text-sm font-medium">नेपाली नाम (Nepali Name)</Label>
                <Input
                  value={editForm.nameNepali}
                  onChange={(e) =>
                    setEditForm((prev) => ({ ...prev, nameNepali: e.target.value }))
                  }
                  className="h-9 text-xs sm:text-sm"
                />
              </div>

              <div className="flex items-center justify-between p-3 border rounded-lg bg-muted/20">
                <Label className="text-xs sm:text-sm font-medium">बैंक खाता (Bank Account)</Label>
                <Switch
                  checked={editForm.isBankAccount}
                  onCheckedChange={(checked) =>
                    setEditForm((prev) => ({
                      ...prev,
                      isBankAccount: checked,
                      isCashAccount: checked ? false : prev.isCashAccount,
                    }))
                  }
                />
              </div>

              <div className="flex items-center justify-between p-3 border rounded-lg bg-muted/20">
                <Label className="text-xs sm:text-sm font-medium">नगद खाता (Cash Account)</Label>
                <Switch
                  checked={editForm.isCashAccount}
                  onCheckedChange={(checked) =>
                    setEditForm((prev) => ({
                      ...prev,
                      isCashAccount: checked,
                      isBankAccount: checked ? false : prev.isBankAccount,
                    }))
                  }
                />
              </div>

              <div className="flex items-center justify-between p-3 border rounded-lg bg-muted/20">
                <Label className="text-xs sm:text-sm font-medium">सक्रिय छ? (Is Active)</Label>
                <Switch
                  checked={editForm.isActive}
                  onCheckedChange={(checked) =>
                    setEditForm((prev) => ({ ...prev, isActive: checked }))
                  }
                />
              </div>
            </div>
            <DialogFooter className="flex flex-col sm:flex-row gap-2">
              <Button type="button" variant="outline" onClick={() => setEditAccountOpen(false)}>
                रद्द गर्नुहोस् (Cancel)
              </Button>
              <Button type="submit" disabled={updatingAccount}>
                {updatingAccount ? "अद्यावधिक हुँदैछ..." : "अद्यावधिक गर्नुहोस् (Update)"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}
