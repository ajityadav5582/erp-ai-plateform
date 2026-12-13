"use client";

import { useEffect, useState, useMemo } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Loader2, UserCheck } from "lucide-react";
import { toast } from "sonner";
import { useUpdateUserMutation, useGetUserQuery } from "@/services/user.service";
import { useGetRolesQuery } from "@/services/role.service";
import { useGetBranchesQuery } from "@/services/branch.service";
import { useGetUserBranchesQuery } from "@/services/user-branch.service";
import { getApiErrorMessage } from "@/services/error-handler";

import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import {
  Form,
  FormControl,
  FormField,
  FormItem,
  FormLabel,
  FormMessage,
} from "@/components/ui/form";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { Separator } from "@/components/ui/separator";
import { Badge } from "@/components/ui/badge";

const editUserSchema = z.object({
  email: z.string().email("Invalid email address"),
  firstName: z.string().min(1, "First name is required").max(50),
  lastName: z.string().min(1, "Last name is required").max(50),
  roleIds: z.array(z.coerce.number()).optional(),
  phoneNumber: z.string().optional(),
  branchId: z.coerce.number().optional(),
  departmentId: z.coerce.number().optional(),
});

type EditUserFormValues = z.infer<typeof editUserSchema>;

interface EditUserDialogProps {
  userId: number | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

export function EditUserDialog({ userId, open, onOpenChange }: EditUserDialogProps) {
  const [updateUser, { isLoading: isUpdating }] = useUpdateUserMutation();
  const { data: user } = useGetUserQuery(userId ?? 0, { skip: !userId });
  const { data: rolesData, isLoading: isLoadingRoles } = useGetRolesQuery({ size: 100 }, { skip: !open });
  const { data: branchesData, isLoading: isLoadingBranches } = useGetBranchesQuery(
    { page: 0, size: 100, sort: "branchName,asc" },
    { skip: !open }
  );
  const {
    data: userBranchesData,
    isLoading: isLoadingAssignments,
    refetch: refetchUserBranches,
  } = useGetUserBranchesQuery(
    { userId: userId ?? 0, page: 0, size: 100 },
    { skip: !open || !userId }
  );

  const branches = useMemo(() => branchesData?.content ?? [], [branchesData]);

  const [selectedBranchIds, setSelectedBranchIds] = useState<number[]>([]);
  const [primaryBranchId, setPrimaryBranchId] = useState<number | undefined>(undefined);
  const [assignmentsLoaded, setAssignmentsLoaded] = useState(false);

  const form = useForm<EditUserFormValues>({
    resolver: zodResolver(editUserSchema),
    defaultValues: {
      email: "",
      firstName: "",
      lastName: "",
      roleIds: [],
      phoneNumber: "",
    },
  });

  useEffect(() => {
    if (!open) {
      setSelectedBranchIds([]);
      setPrimaryBranchId(undefined);
      setAssignmentsLoaded(false);
      return;
    }
    setAssignmentsLoaded(false);
    if (user?.userId) {
      void refetchUserBranches();
    }
  }, [open, user?.userId, refetchUserBranches]);

  useEffect(() => {
    if (user) {
      form.reset({
        email: user.email,
        firstName: user.firstName,
        lastName: user.lastName,
        roleIds: user.roles?.map((r) => r.roleId) ?? (user.roleId ? [user.roleId] : []),
        phoneNumber: user.phoneNumber ?? "",
        branchId: user.branchId ?? undefined,
        departmentId: user.departmentId ?? undefined,
      });
    }
  }, [user, form]);

  useEffect(() => {
    if (!open || !user || assignmentsLoaded) return;
    if (isLoadingBranches || isLoadingAssignments) return;
    const assignments = userBranchesData?.assignments ?? [];

    const ids = assignments.map((a) => a.branchId);
    if (ids.length === 0 && user.branchId) {
      ids.push(user.branchId);
    }
    setSelectedBranchIds(ids);

    const primary =
      assignments.find((a) => a.isPrimary)?.branchId ??
      user.branchId ??
      (ids.length > 0 ? ids[0] : undefined);
    setPrimaryBranchId(primary);

    setAssignmentsLoaded(true);
  }, [open, user, assignmentsLoaded, isLoadingBranches, isLoadingAssignments, userBranchesData]);

  const handleBranchToggle = (branchId: number, checked: boolean) => {
    if (checked) {
      setSelectedBranchIds((prev) => (prev.includes(branchId) ? prev : [...prev, branchId]));
      if (primaryBranchId === undefined) {
        setPrimaryBranchId(branchId);
      }
    } else {
      setSelectedBranchIds((prev) => prev.filter((id) => id !== branchId));
      if (primaryBranchId === branchId) {
        const remaining = selectedBranchIds.filter((id) => id !== branchId);
        setPrimaryBranchId(remaining.length > 0 ? remaining[0] : undefined);
      }
    }
  };

  const handlePrimaryChange = (branchId: number) => {
    if (selectedBranchIds.includes(branchId)) {
      setPrimaryBranchId(branchId);
    }
  };

  const isLoading = isUpdating;

  const onSubmit = async (values: EditUserFormValues) => {
    if (!user || !userId) return;
    try {
      const result = await updateUser({
        userId: user.userId,
        data: {
          ...values,
          branchId: primaryBranchId,
          branchAssignments: selectedBranchIds.map((branchId) => ({
            branchId,
            isPrimary: branchId === primaryBranchId,
          })),
        },
      }).unwrap();

      toast.success(`User ${result.fullName} updated successfully!`);
      onOpenChange(false);
    } catch (err) {
      toast.error("Failed to update user", {
        description: getApiErrorMessage(err),
      });
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-2xl max-h-[90vh] overflow-y-auto">
        <DialogHeader>
          <div className="flex items-center gap-3">
            <div className="flex size-10 items-center justify-center rounded-lg bg-primary/10 text-primary">
              <UserCheck className="size-5" />
            </div>
            <div>
              <DialogTitle>Edit User Profile</DialogTitle>
              <DialogDescription>
                Update details for @{user?.username} ({user?.fullName})
              </DialogDescription>
            </div>
          </div>
        </DialogHeader>

        <Form {...form}>
          <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-6 py-2">
            <section className="space-y-4">
              <h3 className="text-sm font-semibold text-muted-foreground">Basic Information</h3>
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <FormField
                  control={form.control}
                  name="firstName"
                  render={({ field }) => (
                    <FormItem>
                      <FormLabel>First Name *</FormLabel>
                      <FormControl>
                        <Input placeholder="John" disabled={isLoading} {...field} />
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />

                <FormField
                  control={form.control}
                  name="lastName"
                  render={({ field }) => (
                    <FormItem>
                      <FormLabel>Last Name *</FormLabel>
                      <FormControl>
                        <Input placeholder="Doe" disabled={isLoading} {...field} />
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />
              </div>

              <FormField
                control={form.control}
                name="email"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel>Email Address *</FormLabel>
                    <FormControl>
                      <Input placeholder="john@example.com" type="email" disabled={isLoading} {...field} />
                    </FormControl>
                    <FormMessage />
                  </FormItem>
                )}
              />
            </section>

            <Separator />

            <section className="space-y-4">
              <h3 className="text-sm font-semibold text-muted-foreground">Roles & Contact</h3>
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <FormField
                  control={form.control}
                  name="roleIds"
                  render={({ field }) => (
                    <FormItem>
                      <FormLabel>User Roles</FormLabel>
                      <FormControl>
                        <div className="max-h-44 overflow-y-auto rounded-md border border-input p-2">
                          <div className="grid grid-cols-1 gap-1 sm:grid-cols-2">
                            {isLoadingRoles ? (
                              <p className="col-span-full text-sm text-muted-foreground">Loading roles...</p>
                            ) : (
                              rolesData?.content.map((role) => (
                                <label
                                  key={role.id}
                                  className="flex items-center gap-2 cursor-pointer rounded p-1.5 hover:bg-muted/50"
                                >
                                  <input
                                    type="checkbox"
                                    checked={field.value?.includes(role.id) ?? false}
                                    onChange={(e) => {
                                      const current = field.value ?? [];
                                      if (e.target.checked) {
                                        field.onChange([...current, role.id]);
                                      } else {
                                        field.onChange(current.filter((id) => id !== role.id));
                                      }
                                    }}
                                    disabled={isLoading || isLoadingRoles}
                                    className="h-4 w-4 rounded border-gray-300 text-primary focus:ring-primary"
                                  />
                                  <span className="text-sm">
                                    {role.roleName} <span className="text-muted-foreground">({role.roleCode})</span>
                                  </span>
                                </label>
                              ))
                            )}
                          </div>
                        </div>
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />

                <FormField
                  control={form.control}
                  name="phoneNumber"
                  render={({ field }) => (
                    <FormItem>
                      <FormLabel>Phone Number</FormLabel>
                      <FormControl>
                        <Input placeholder="+977 9800000000" disabled={isLoading} {...field} />
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />
              </div>
            </section>

            <Separator />

            <section className="space-y-4">
              <div className="flex flex-col gap-1 sm:flex-row sm:items-center sm:justify-between">
                <h3 className="text-sm font-semibold text-muted-foreground">Company & Branch Assignment</h3>
                <p className="text-xs text-muted-foreground">Select one or more branches. Exactly one must be primary.</p>
              </div>
              {isLoadingAssignments ? (
                <p className="text-sm text-muted-foreground">Loading branch assignments...</p>
              ) : (
                <div className="max-h-52 overflow-y-auto rounded-md border border-input p-2">
                  {branches.length === 0 ? (
                    <p className="text-sm text-muted-foreground">No branches available.</p>
                  ) : (
                    <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                      {branches.map((branch) => {
                        const isSelected = selectedBranchIds.includes(branch.id);
                        return (
                          <div
                            key={branch.id}
                            className="flex items-center justify-between gap-2 rounded-md p-2 hover:bg-muted/40"
                          >
                            <label className="flex min-w-0 flex-1 items-center gap-2 cursor-pointer">
                              <Checkbox
                                checked={isSelected}
                                onCheckedChange={(checked) => handleBranchToggle(branch.id, !!checked)}
                                disabled={isLoading}
                              />
                              <span className="truncate text-sm">
                                {branch.branchName}{" "}
                                <span className="text-muted-foreground">({branch.branchCode})</span>
                              </span>
                              {branch.isHeadOffice ? <Badge variant="secondary">Head Office</Badge> : null}
                            </label>
                            {isSelected ? (
                              <label className="flex shrink-0 items-center gap-1 text-xs text-muted-foreground">
                                <input
                                  type="radio"
                                  name="primaryBranchEdit"
                                  checked={primaryBranchId === branch.id}
                                  onChange={() => handlePrimaryChange(branch.id)}
                                  disabled={isLoading}
                                  className="h-4 w-4"
                                />
                                Primary
                              </label>
                            ) : null}
                          </div>
                        );
                      })}
                    </div>
                  )}
                </div>
              )}
            </section>

            <DialogFooter className="flex-col-reverse gap-2 sm:flex-row sm:justify-end">
              <Button type="button" variant="outline" onClick={() => onOpenChange(false)} disabled={isLoading} className="w-full sm:w-auto">
                Cancel
              </Button>
              <Button type="submit" disabled={isLoading} className="w-full sm:w-auto">
                {isLoading && <Loader2 className="mr-2 size-4 animate-spin" />}
                {isLoading ? "Saving..." : "Save Changes"}
              </Button>
            </DialogFooter>
          </form>
        </Form>
      </DialogContent>
    </Dialog>
  );
}
