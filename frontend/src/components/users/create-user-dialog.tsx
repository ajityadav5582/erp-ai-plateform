"use client";

import { useState, useEffect, useMemo } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Loader2, UserPlus, Eye, EyeOff } from "lucide-react";
import { toast } from "sonner";
import { useCreateUserMutation } from "@/services/user.service";
import { useGetRolesQuery } from "@/services/role.service";
import { useGetBranchesQuery } from "@/services/branch.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { useAppSelector } from "@/store/hooks";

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

const createUserSchema = z.object({
  username: z
    .string()
    .min(3, "Username must be at least 3 characters")
    .max(50, "Username must not exceed 50 characters")
    .regex(/^[a-zA-Z0-9._-]+$/, "Username can only contain letters, numbers, dots, hyphens, and underscores"),
  email: z.string().email("Invalid email address"),
  firstName: z.string().min(1, "First name is required").max(50),
  lastName: z.string().min(1, "Last name is required").max(50),
  password: z.string().optional(),
  roleIds: z.array(z.coerce.number()).optional(),
  phoneNumber: z.string().optional(),
  branchId: z.coerce.number().optional(),
  departmentId: z.coerce.number().optional(),
});

type CreateUserFormValues = z.infer<typeof createUserSchema>;

interface CreateUserDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

export function CreateUserDialog({ open, onOpenChange }: CreateUserDialogProps) {
  const [createUser, { isLoading: isCreating }] = useCreateUserMutation();
  const { data: rolesData, isLoading: isLoadingRoles } = useGetRolesQuery({ size: 100 }, { skip: !open });
  const { data: branchesData, isLoading: isLoadingBranches } = useGetBranchesQuery(
    { page: 0, size: 100, sort: "branchName,asc" },
    { skip: !open }
  );
  const [showPassword, setShowPassword] = useState(false);

  const [selectedBranchIds, setSelectedBranchIds] = useState<number[]>([]);
  const [primaryBranchId, setPrimaryBranchId] = useState<number | undefined>(undefined);
  const [branchInitialized, setBranchInitialized] = useState(false);

  const branches = useMemo(() => branchesData?.content ?? [], [branchesData]);
  const activeBranchId = useAppSelector((state) => state.branch.activeBranchId);

  const form = useForm<CreateUserFormValues>({
    resolver: zodResolver(createUserSchema),
    defaultValues: {
      username: "",
      email: "",
      firstName: "",
      lastName: "",
      password: "",
      roleIds: [],
      phoneNumber: "",
    },
  });

  useEffect(() => {
    if (!open) {
      form.reset();
      setSelectedBranchIds([]);
      setPrimaryBranchId(undefined);
      setBranchInitialized(false);
      return;
    }
    if (!branchInitialized && branches.length > 0) {
      // Default to the operator's active branch, then head office, then the first branch.
      const active = activeBranchId != null ? branches.find((b) => b.id === activeBranchId) : undefined;
      const headOffice = branches.find((b) => b.isHeadOffice) ?? branches[0];
      const preferred = active ?? headOffice;
      if (preferred) {
        setSelectedBranchIds([preferred.id]);
        setPrimaryBranchId(preferred.id);
      }
      setBranchInitialized(true);
    }
  }, [open, branches, branchInitialized, form, activeBranchId]);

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

  const isLoading = isCreating;

  const onSubmit = async (values: CreateUserFormValues) => {
    try {
      const payload = {
        ...values,
        password: values.password && values.password.trim() !== "" ? values.password : "UserPassword123!",
        roleIds: values.roleIds && values.roleIds.length > 0 ? values.roleIds : undefined,
        branchId: primaryBranchId,
        branchAssignments: selectedBranchIds.map((branchId) => ({
          branchId,
          isPrimary: branchId === primaryBranchId,
        })),
      };
      const result = await createUser(payload).unwrap();

      toast.success(`User ${result.fullName} created successfully!`, {
        description: `Username: ${result.username} (Email: ${result.email})`,
      });

      onOpenChange(false);
    } catch (err) {
      toast.error("Failed to create user", {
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
              <UserPlus className="size-5" />
            </div>
            <div>
              <DialogTitle>Add New User</DialogTitle>
              <DialogDescription>
                Create a new user profile and assign roles, branches, and contact details.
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

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <FormField
                  control={form.control}
                  name="username"
                  render={({ field }) => (
                    <FormItem>
                      <FormLabel>Username *</FormLabel>
                      <FormControl>
                        <Input placeholder="johndoe" disabled={isLoading} {...field} />
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />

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
              </div>

              <FormField
                control={form.control}
                name="password"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel>Initial Password (Optional)</FormLabel>
                    <FormControl>
                      <div className="relative">
                        <Input
                          type={showPassword ? "text" : "password"}
                          placeholder="Leave blank for default (UserPassword123!)"
                          disabled={isLoading}
                          className="pr-10"
                          {...field}
                        />
                        <Button
                          type="button"
                          variant="ghost"
                          size="icon-sm"
                          className="absolute right-1 top-1/2 -translate-y-1/2"
                          onClick={() => setShowPassword((prev) => !prev)}
                        >
                          {showPassword ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
                        </Button>
                      </div>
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
              <div className="flex items-center justify-between gap-2">
                <h3 className="text-sm font-semibold text-muted-foreground">Company & Branch Assignment</h3>
                <p className="text-xs text-muted-foreground">Select one or more branches. Exactly one must be primary.</p>
              </div>
              <div className="max-h-52 overflow-y-auto rounded-md border border-input p-2">
                {isLoadingBranches ? (
                  <p className="text-sm text-muted-foreground">Loading branches...</p>
                ) : branches.length === 0 ? (
                  <p className="text-sm text-muted-foreground">No branches available.</p>
                ) : (
                  <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                    {branches.map((branch) => {
                      const isSelected = selectedBranchIds.includes(branch.id);
                      return (
                        <div
                          key={branch.id}
                          className="flex items-center justify-between gap-2 rounded-md border border-transparent p-2 hover:bg-muted/40"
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
                                name="primaryBranchCreate"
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
            </section>

            <DialogFooter className="flex-col-reverse gap-2 sm:flex-row sm:justify-end">
              <Button type="button" variant="outline" onClick={() => onOpenChange(false)} disabled={isLoading} className="w-full sm:w-auto">
                Cancel
              </Button>
              <Button type="submit" disabled={isLoading} className="w-full sm:w-auto">
                {isLoading && <Loader2 className="mr-2 size-4 animate-spin" />}
                {isLoading ? "Creating..." : "Create User"}
              </Button>
            </DialogFooter>
          </form>
        </Form>
      </DialogContent>
    </Dialog>
  );
}
