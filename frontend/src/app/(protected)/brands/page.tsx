"use client";

import { useState, useMemo } from "react";
import {
  Tag,
  Plus,
  Search,
  RefreshCw,
  MoreVertical,
  Pencil,
  Trash2,
  CheckCircle2,
  PauseCircle,
  ChevronLeft,
  ChevronRight,
} from "lucide-react";
import dynamic from "next/dynamic";
import { toast } from "sonner";
import {
  useGetBrandsQuery,
  useUpdateBrandMutation,
  type Brand,
} from "@/services/brand.service";
import { BrandStatusBadge } from "@/components/brands/brand-status-badge";
import { PermissionGate } from "@/components/auth/permission-gate";
import { Avatar, AvatarFallback } from "@/components/ui/avatar";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { getApiErrorMessage } from "@/services/error-handler";

const CreateBrandDialog = dynamic(
  () =>
    import("@/components/brands/create-brand-dialog").then((mod) => ({
      default: mod.CreateBrandDialog,
    })),
  { ssr: false, loading: () => null }
);

const EditBrandDialog = dynamic(
  () =>
    import("@/components/brands/edit-brand-dialog").then((mod) => ({
      default: mod.EditBrandDialog,
    })),
  { ssr: false, loading: () => null }
);

const DeleteBrandDialog = dynamic(
  () =>
    import("@/components/brands/delete-brand-dialog").then((mod) => ({
      default: mod.DeleteBrandDialog,
    })),
  { ssr: false, loading: () => null }
);

export default function BrandsPage() {
  const [page, setPage] = useState(0);
  const [pageSize] = useState(15);
  const [searchTerm, setSearchTerm] = useState("");
  const [statusFilter, setStatusFilter] = useState<"ALL" | "ACTIVE" | "INACTIVE">("ALL");

  // Modals state
  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [brandToEdit, setBrandToEdit] = useState<Brand | null>(null);
  const [brandToDelete, setBrandToDelete] = useState<Brand | null>(null);

  // Queries & Mutations
  const {
    data,
    isLoading,
    isFetching,
    refetch,
  } = useGetBrandsQuery({ page, size: pageSize });

  const [updateBrand] = useUpdateBrandMutation();

  const rawBrands = useMemo(() => data?.content ?? [], [data?.content]);
  const totalElements = data?.totalElements ?? 0;
  const totalPages = data?.totalPages ?? 1;

  // Filter in-memory for search and status
  const filteredBrands = useMemo(() => {
    return rawBrands.filter((brand) => {
      if (statusFilter === "ACTIVE" && !brand.isActive) return false;
      if (statusFilter === "INACTIVE" && brand.isActive) return false;

      if (!searchTerm.trim()) return true;
      const term = searchTerm.toLowerCase();
      const matchName = brand.name?.toLowerCase().includes(term);
      const matchCode = brand.code?.toLowerCase().includes(term);
      const matchDesc = brand.description?.toLowerCase().includes(term);
      return matchName || matchCode || matchDesc;
    });
  }, [rawBrands, searchTerm, statusFilter]);

  const handleToggleActive = async (brand: Brand) => {
    try {
      await updateBrand({
        id: brand.id,
        data: {
          isActive: !brand.isActive,
        },
      }).unwrap();
      toast.success(
        `Brand "${brand.name}" ${!brand.isActive ? "activated" : "deactivated"}.`
      );
    } catch (err) {
      toast.error("Failed to update brand status", {
        description: getApiErrorMessage(err),
      });
    }
  };

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      {/* ---------------- Page Header ---------------- */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="flex items-center gap-2">
            <h1 className="text-2xl font-bold tracking-tight text-foreground sm:text-3xl">
              Brand Master
            </h1>
            <span className="inline-flex items-center rounded-full bg-primary/10 px-2.5 py-0.5 text-xs font-semibold text-primary">
              {totalElements} Brands
            </span>
          </div>
          <p className="mt-1 text-sm text-muted-foreground">
            Manage product manufacturers, labels, and brands across your item inventory.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <PermissionGate permission="BRAND_CREATE">
            <Button
              onClick={() => setIsCreateOpen(true)}
              className="gap-2 shadow-xs"
            >
              <Plus className="size-4" />
              Add Brand
            </Button>
          </PermissionGate>
        </div>
      </div>

      {/* ---------------- Filter & Search Toolbar ---------------- */}
      <div className="flex flex-col gap-3 rounded-xl border border-border bg-card p-3 shadow-xs sm:flex-row sm:items-center sm:justify-between">
        <div className="flex flex-1 flex-wrap items-center gap-2 sm:gap-3">
          <div className="relative min-w-[220px] max-w-sm flex-1">
            <Search className="absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
            <Input
              placeholder="Search by brand name, code or description..."
              value={searchTerm}
              onChange={(e) => setSearchTerm(e.target.value)}
              className="h-9 pl-9 text-xs"
            />
          </div>

          <div className="flex items-center rounded-lg border border-border/80 bg-muted/40 p-0.5 text-xs">
            <button
              type="button"
              onClick={() => setStatusFilter("ALL")}
              className={`rounded-md px-2.5 py-1 font-medium transition-colors ${
                statusFilter === "ALL"
                  ? "bg-background text-foreground shadow-2xs"
                  : "text-muted-foreground hover:text-foreground"
              }`}
            >
              All
            </button>
            <button
              type="button"
              onClick={() => setStatusFilter("ACTIVE")}
              className={`rounded-md px-2.5 py-1 font-medium transition-colors ${
                statusFilter === "ACTIVE"
                  ? "bg-background text-foreground shadow-2xs"
                  : "text-muted-foreground hover:text-foreground"
              }`}
            >
              Active
            </button>
            <button
              type="button"
              onClick={() => setStatusFilter("INACTIVE")}
              className={`rounded-md px-2.5 py-1 font-medium transition-colors ${
                statusFilter === "INACTIVE"
                  ? "bg-background text-foreground shadow-2xs"
                  : "text-muted-foreground hover:text-foreground"
              }`}
            >
              Inactive
            </button>
          </div>
        </div>

        <Button
          variant="outline"
          size="sm"
          onClick={() => refetch()}
          disabled={isFetching}
          className="h-9 gap-1.5 self-end sm:self-auto text-xs"
        >
          <RefreshCw className={`size-3.5 ${isFetching ? "animate-spin" : ""}`} />
          Refresh
        </Button>
      </div>

      {/* ---------------- Main Brands Table ---------------- */}
      <div className="overflow-hidden rounded-xl border border-border bg-card shadow-xs">
        <Table>
          <TableHeader className="bg-muted/40">
            <TableRow>
              <TableHead className="text-xs font-semibold">Brand</TableHead>
              <TableHead className="text-xs font-semibold">Code</TableHead>
              <TableHead className="text-xs font-semibold">Description</TableHead>
              <TableHead className="text-xs font-semibold">Status</TableHead>
              <TableHead className="text-xs font-semibold">Updated</TableHead>
              <TableHead className="text-right text-xs font-semibold">Actions</TableHead>
            </TableRow>
          </TableHeader>

          <TableBody>
            {isLoading ? (
              <TableRow>
                <TableCell colSpan={6} className="h-48 text-center text-sm text-muted-foreground">
                  Loading brand masters…
                </TableCell>
              </TableRow>
            ) : filteredBrands.length === 0 ? (
              <TableRow>
                <TableCell colSpan={6} className="h-48 text-center">
                  <div className="flex flex-col items-center justify-center gap-2">
                    <div className="flex size-12 items-center justify-center rounded-full bg-muted text-muted-foreground">
                      <Tag className="size-6" />
                    </div>
                    <p className="text-sm font-semibold text-foreground">No brands found</p>
                    <p className="max-w-sm text-xs text-muted-foreground">
                      {searchTerm
                        ? "No brands match your search query."
                        : "No brands registered yet. Click 'Add Brand' to create your first manufacturer/brand."}
                    </p>
                    {searchTerm && (
                      <Button variant="link" size="sm" onClick={() => setSearchTerm("")}>
                        Clear Search
                      </Button>
                    )}
                  </div>
                </TableCell>
              </TableRow>
            ) : (
              filteredBrands.map((brand) => {
                const initials = brand.name?.[0]?.toUpperCase() ?? "B";
                return (
                  <TableRow key={brand.id} className="group transition-colors hover:bg-muted/40">
                    {/* Brand Name with Avatar */}
                    <TableCell>
                      <div className="flex items-center gap-3">
                        <Avatar className="size-8 border border-border">
                          <AvatarFallback className="bg-primary/10 text-xs font-bold text-primary">
                            {initials}
                          </AvatarFallback>
                        </Avatar>
                        <div>
                          <p className="font-semibold text-foreground text-sm">{brand.name}</p>
                          <p className="text-[11px] text-muted-foreground font-mono">ID: {brand.id}</p>
                        </div>
                      </div>
                    </TableCell>

                    {/* Brand Code */}
                    <TableCell>
                      {brand.code ? (
                        <span className="rounded bg-muted px-2 py-0.5 font-mono text-xs text-foreground border">
                          {brand.code}
                        </span>
                      ) : (
                        <span className="text-xs text-muted-foreground">—</span>
                      )}
                    </TableCell>

                    {/* Description */}
                    <TableCell className="max-w-xs truncate text-xs text-muted-foreground">
                      {brand.description || "—"}
                    </TableCell>

                    {/* Status Badge */}
                    <TableCell>
                      <BrandStatusBadge isActive={brand.isActive} />
                    </TableCell>

                    {/* Updated At */}
                    <TableCell className="text-xs text-muted-foreground">
                      {brand.updatedAt
                        ? new Date(brand.updatedAt).toLocaleDateString()
                        : brand.createdAt
                        ? new Date(brand.createdAt).toLocaleDateString()
                        : "—"}
                    </TableCell>

                    {/* Actions Menu */}
                    <TableCell className="text-right">
                      <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                          <Button variant="ghost" size="icon" className="size-8">
                            <MoreVertical className="size-4" />
                            <span className="sr-only">Actions</span>
                          </Button>
                        </DropdownMenuTrigger>
                        <DropdownMenuContent align="end" className="w-44 text-xs">
                          <PermissionGate permission="BRAND_UPDATE">
                            <DropdownMenuItem onClick={() => setBrandToEdit(brand)}>
                              <Pencil className="mr-2 size-3.5 text-muted-foreground" />
                              Edit Brand
                            </DropdownMenuItem>

                            <DropdownMenuItem onClick={() => handleToggleActive(brand)}>
                              {brand.isActive ? (
                                <>
                                  <PauseCircle className="mr-2 size-3.5 text-amber-600" />
                                  Deactivate
                                </>
                              ) : (
                                <>
                                  <CheckCircle2 className="mr-2 size-3.5 text-emerald-600" />
                                  Activate
                                </>
                              )}
                            </DropdownMenuItem>
                          </PermissionGate>

                          <PermissionGate permission="BRAND_DELETE">
                            <DropdownMenuSeparator />
                            <DropdownMenuItem
                              onClick={() => setBrandToDelete(brand)}
                              className="text-destructive focus:bg-destructive/10 focus:text-destructive"
                            >
                              <Trash2 className="mr-2 size-3.5" />
                              Delete Brand
                            </DropdownMenuItem>
                          </PermissionGate>
                        </DropdownMenuContent>
                      </DropdownMenu>
                    </TableCell>
                  </TableRow>
                );
              })
            )}
          </TableBody>
        </Table>

        {/* ---------------- Pagination Footer ---------------- */}
        {totalPages > 1 && (
          <div className="flex items-center justify-between border-t border-border px-4 py-3 text-xs text-muted-foreground">
            <div>
              Showing page {page + 1} of {totalPages} ({totalElements} items)
            </div>
            <div className="flex items-center gap-1.5">
              <Button
                variant="outline"
                size="sm"
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                disabled={page === 0}
                className="h-8 gap-1 text-xs px-2.5"
              >
                <ChevronLeft className="size-3.5" />
                Previous
              </Button>
              <Button
                variant="outline"
                size="sm"
                onClick={() => setPage((p) => Math.min(totalPages - 1, p + 1))}
                disabled={page >= totalPages - 1}
                className="h-8 gap-1 text-xs px-2.5"
              >
                Next
                <ChevronRight className="size-3.5" />
              </Button>
            </div>
          </div>
        )}
      </div>

      {/* ---------------- Modals ---------------- */}
      <CreateBrandDialog
        open={isCreateOpen}
        onOpenChange={setIsCreateOpen}
        onSuccess={() => refetch()}
      />

      <EditBrandDialog
        brand={brandToEdit}
        open={Boolean(brandToEdit)}
        onOpenChange={(open) => !open && setBrandToEdit(null)}
        onSuccess={() => refetch()}
      />

      <DeleteBrandDialog
        brand={brandToDelete}
        open={Boolean(brandToDelete)}
        onOpenChange={(open) => !open && setBrandToDelete(null)}
        onSuccess={() => refetch()}
      />
    </div>
  );
}

