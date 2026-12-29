"use client";

import * as React from "react";
import {
  Plus,
  Search,
  CheckCircle2,
  XCircle,
  FileText,
  ArrowUpRight,
  ArrowDownRight,
  Warehouse,
  Eye,
  Trash2,
} from "lucide-react";
import {
  useGetStockAdjustmentsQuery,
  useCreateStockAdjustmentMutation,
  usePostStockAdjustmentMutation,
  useCancelStockAdjustmentMutation,
  type StockAdjustment,
  type StockAdjustmentReason,
  type AdjustmentType,
  ADJUSTMENT_REASON_LABELS,
  ADJUSTMENT_REASONS,
} from "@/services/stock-adjustment.service";
import { useGetActiveWarehousesQuery } from "@/services/warehouse.service";
import { useGetActiveItemsQuery } from "@/services/item.service";
import { useAppSelector } from "@/store/hooks";
import { ListPageHeader } from "@/components/common/list-page-header";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent } from "@/components/ui/card";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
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
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";

export default function StockAdjustmentsPage() {
  const [page] = React.useState(0);
  const [searchTerm, setSearchTerm] = React.useState("");
  const [selectedWarehouseId, setSelectedWarehouseId] = React.useState<string>("ALL");

  const [createDialogOpen, setCreateDialogOpen] = React.useState(false);
  const [viewAdjustment, setViewAdjustment] = React.useState<StockAdjustment | null>(null);

  const { data: adjData, isLoading, isFetching } = useGetStockAdjustmentsQuery({
    page,
    size: 20,
    sort: "createdAt,desc",
    warehouseId: selectedWarehouseId !== "ALL" ? Number(selectedWarehouseId) : undefined,
    term: searchTerm || undefined,
  });

  const activeBranchId = useAppSelector((state) => state.branch.activeBranchId);
  const { data: activeWarehouses } = useGetActiveWarehousesQuery(undefined, {
    skip: !activeBranchId,
  });
  const { data: itemsData } = useGetActiveItemsQuery({ size: 200 });

  const [createAdjustment, { isLoading: isCreating }] = useCreateStockAdjustmentMutation();
  const [postAdjustment, { isLoading: isPosting }] = usePostStockAdjustmentMutation();
  const [cancelAdjustment] = useCancelStockAdjustmentMutation();

  const [formWarehouseId, setFormWarehouseId] = React.useState<string>("");
  const [formDate, setFormDate] = React.useState<string>(
    new Date().toISOString().substring(0, 10)
  );
  const [formReason, setFormReason] = React.useState<StockAdjustmentReason>("DAMAGED");
  const [formNotes, setFormNotes] = React.useState("");
  const [lines, setLines] = React.useState<
    {
      itemId: string;
      unitId: string;
      adjustmentType: AdjustmentType;
      quantity: string;
      unitCost: string;
      notes: string;
    }[]
  >([
    {
      itemId: "",
      unitId: "",
      adjustmentType: "DECREASE",
      quantity: "1",
      unitCost: "0",
      notes: "",
    },
  ]);

  const warehouses = activeWarehouses ?? [];
  const items = itemsData?.content ?? [];
  const adjustments = adjData?.content ?? [];

  const handleOpenCreate = () => {
    if (warehouses.length > 0 && !formWarehouseId && warehouses[0]) {
      setFormWarehouseId(String(warehouses[0].id));
    }
    setFormDate(new Date().toISOString().substring(0, 10));
    setFormReason("DAMAGED");
    setFormNotes("");
    setLines([
      {
        itemId: "",
        unitId: "",
        adjustmentType: "DECREASE",
        quantity: "1",
        unitCost: "0",
        notes: "",
      },
    ]);
    setCreateDialogOpen(true);
  };

  const handleAddLine = () => {
    setLines((prev) => [
      ...prev,
      {
        itemId: "",
        unitId: "",
        adjustmentType: "DECREASE",
        quantity: "1",
        unitCost: "0",
        notes: "",
      },
    ]);
  };

  const handleRemoveLine = (index: number) => {
    setLines((prev) => prev.filter((_, i) => i !== index));
  };

  const handleLineItemChange = (index: number, itemId: string) => {
    const item = items.find((i) => String(i.id) === itemId);
    setLines((prev) =>
      prev.map((l, i) =>
        i === index
          ? {
              ...l,
              itemId,
              unitId: item?.uomId ? String(item.uomId) : l.unitId,
              unitCost: item?.purchasePrice ? String(item.purchasePrice) : "0",
            }
          : l
      )
    );
  };

  const handleSubmitCreate = async (autoPost: boolean = false) => {
    if (!formWarehouseId) {
      toast.error("Please select a warehouse");
      return;
    }
    if (lines.length === 0 || lines.some((l) => !l.itemId || Number(l.quantity) <= 0)) {
      toast.error("Please select valid items and quantities for all lines");
      return;
    }

    try {
      const created = await createAdjustment({
        warehouseId: Number(formWarehouseId),
        adjustmentDate: formDate,
        reason: formReason,
        notes: formNotes,
        lines: lines.map((l) => ({
          itemId: Number(l.itemId),
          unitId: Number(l.unitId || 1),
          adjustmentType: l.adjustmentType,
          quantity: Number(l.quantity),
          unitCost: Number(l.unitCost || 0),
          notes: l.notes,
        })),
      }).unwrap();

      toast.success(`Stock Adjustment ${created.adjustmentNumber} created`);

      if (autoPost) {
        await postAdjustment(created.id).unwrap();
        toast.success(`Stock Adjustment ${created.adjustmentNumber} posted to stock ledger`);
      }

      setCreateDialogOpen(false);
    } catch (err) {
      toast.error("Failed to save stock adjustment", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const handlePost = async (id: number) => {
    if (!window.confirm("Post this adjustment to update physical stock? This action will write immutable ledger movements.")) {
      return;
    }
    try {
      await postAdjustment(id).unwrap();
      toast.success("Adjustment posted successfully and stock updated");
      if (viewAdjustment?.id === id) {
        setViewAdjustment(null);
      }
    } catch (err) {
      toast.error("Failed to post adjustment", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const handleCancel = async (id: number) => {
    if (!window.confirm("Cancel this draft adjustment?")) return;
    try {
      await cancelAdjustment(id).unwrap();
      toast.success("Adjustment cancelled");
      if (viewAdjustment?.id === id) {
        setViewAdjustment(null);
      }
    } catch (err) {
      toast.error("Failed to cancel adjustment", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const totalQty = lines.reduce((s, l) => s + (l.adjustmentType === "DECREASE" ? -Number(l.quantity || 0) : Number(l.quantity || 0)), 0);
  const totalCost = lines.reduce((s, l) => s + Number(l.quantity || 0) * Number(l.unitCost || 0), 0);

  return (
    <div className="space-y-6 p-4 sm:p-6 lg:p-8">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <ListPageHeader
          title="Stock Adjustments (भौतिक मौज्दात मिलान)"
          description="Physical inventory reconciliations, cycle count adjustments, damaged goods write-offs, and shrinkage records."
          count={adjData?.totalElements}
          countLabel="Adjustments"
        />
        <Button onClick={handleOpenCreate} className="gap-1.5 shadow-sm w-full sm:w-auto min-h-[42px]">
          <Plus className="h-4 w-4" />
          New Stock Adjustment
        </Button>
      </div>

      <Card className="border border-border shadow-sm">
        <CardContent className="p-4 flex flex-col sm:flex-row gap-3 items-center justify-between">
          <div className="relative w-full sm:max-w-sm">
            <Search className="absolute left-2.5 top-2.5 h-4 w-4 text-muted-foreground" />
            <Input
              placeholder="Search adjustment #..."
              value={searchTerm}
              onChange={(e) => setSearchTerm(e.target.value)}
              className="pl-8 text-sm w-full h-10"
            />
          </div>

          <div className="flex items-center gap-2.5 w-full sm:w-auto">
            <Select value={selectedWarehouseId} onValueChange={setSelectedWarehouseId}>
              <SelectTrigger className="w-full sm:w-56 text-xs h-10">
                <SelectValue placeholder="Warehouse: All" />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="ALL">All Warehouses</SelectItem>
                {warehouses.map((w) => (
                  <SelectItem key={w.id} value={String(w.id)}>
                    {w.name}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
        </CardContent>
      </Card>

      {/* Mobile cards */}
      <div className="md:hidden space-y-3">
        {isLoading || isFetching ? (
          <p className="text-center py-8 text-muted-foreground">Loading stock adjustments...</p>
        ) : adjustments.length === 0 ? (
          <div className="text-center py-12 text-muted-foreground space-y-2">
            <FileText className="h-8 w-8 mx-auto opacity-40" />
            <p className="font-medium">No stock adjustments recorded yet.</p>
          </div>
        ) : (
          adjustments.map((adj) => (
            <Card key={adj.id} className="p-3 space-y-2">
              <div className="flex items-center justify-between">
                <span className="font-mono font-semibold text-primary text-sm">{adj.adjustmentNumber}</span>
                {adj.status === "POSTED" ? (
                  <Badge className="bg-emerald-500/10 text-emerald-700 border-emerald-500/20 text-xs">POSTED</Badge>
                ) : adj.status === "CANCELLED" ? (
                  <Badge variant="destructive" className="text-xs">CANCELLED</Badge>
                ) : (
                  <Badge variant="outline" className="text-amber-600 border-amber-300 text-xs">DRAFT</Badge>
                )}
              </div>
              <div className="text-xs text-muted-foreground">{adj.adjustmentDate} · {adj.warehouseName || `Warehouse #${adj.warehouseId}`}</div>
              <div className="text-xs">{ADJUSTMENT_REASON_LABELS[adj.reason] || adj.reason}</div>
              <div className="flex items-center justify-between">
                <span className="font-mono font-medium text-xs tabular-nums">NPR {Number(adj.totalCost || 0).toLocaleString(undefined, { minimumFractionDigits: 2 })}</span>
                <div className="flex gap-1.5">
                  <Button variant="ghost" size="sm" onClick={() => setViewAdjustment(adj)} className="h-8 px-2 text-xs">
                    <Eye className="h-3.5 w-3.5 mr-1" /> View
                  </Button>
                  {adj.status === "DRAFT" && (
                    <Button variant="default" size="sm" onClick={() => handlePost(adj.id)} disabled={isPosting} className="h-8 px-2 text-xs">
                      Post
                    </Button>
                  )}
                </div>
              </div>
            </Card>
          ))
        )}
      </div>

      {/* Desktop table */}
      <div className="hidden md:block rounded-xl border border-border bg-card shadow-sm overflow-x-auto">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Adjustment #</TableHead>
              <TableHead>Date</TableHead>
              <TableHead>Warehouse</TableHead>
              <TableHead>Reason</TableHead>
              <TableHead>Status</TableHead>
              <TableHead className="text-right">Total Cost (NPR)</TableHead>
              <TableHead className="text-right">Actions</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading || isFetching ? (
              <TableRow>
                <TableCell colSpan={7} className="text-center py-8 text-muted-foreground">
                  Loading stock adjustments...
                </TableCell>
              </TableRow>
            ) : adjustments.length === 0 ? (
              <TableRow>
                <TableCell colSpan={7} className="text-center py-12 text-muted-foreground space-y-2">
                  <FileText className="h-8 w-8 mx-auto opacity-40" />
                  <p className="font-medium">No stock adjustments recorded yet.</p>
                  <p className="text-xs">Click &apos;New Stock Adjustment&apos; to log physical count reconciliations or damaged write-offs.</p>
                </TableCell>
              </TableRow>
            ) : (
              adjustments.map((adj) => (
                <TableRow key={adj.id} className="hover:bg-muted/40 transition-colors">
                  <TableCell className="font-mono font-semibold text-primary">
                    {adj.adjustmentNumber}
                  </TableCell>
                  <TableCell className="text-xs">{adj.adjustmentDate}</TableCell>
                  <TableCell className="text-xs font-medium">
                    {adj.warehouseName || `Warehouse #${adj.warehouseId}`}
                  </TableCell>
                  <TableCell className="text-xs">
                    {ADJUSTMENT_REASON_LABELS[adj.reason] || adj.reason}
                  </TableCell>
                  <TableCell>
                    {adj.status === "POSTED" ? (
                      <Badge className="bg-emerald-500/10 text-emerald-700 dark:text-emerald-300 border-emerald-500/20 font-medium text-xs">
                        <CheckCircle2 className="mr-1 h-3 w-3" /> POSTED
                      </Badge>
                    ) : adj.status === "CANCELLED" ? (
                      <Badge variant="destructive" className="font-medium text-xs">
                        <XCircle className="mr-1 h-3 w-3" /> CANCELLED
                      </Badge>
                    ) : (
                      <Badge variant="outline" className="text-amber-600 border-amber-300 font-medium text-xs">
                        DRAFT
                      </Badge>
                    )}
                  </TableCell>
                  <TableCell className="text-right font-mono font-medium text-xs tabular-nums">
                    NPR {Number(adj.totalCost || 0).toLocaleString(undefined, { minimumFractionDigits: 2 })}
                  </TableCell>
                  <TableCell className="text-right space-x-1.5">
                    <Button
                      variant="ghost"
                      size="sm"
                      onClick={() => setViewAdjustment(adj)}
                      className="h-8 px-2 text-xs"
                    >
                      <Eye className="h-3.5 w-3.5 mr-1" /> View
                    </Button>
                    {adj.status === "DRAFT" && (
                      <Button
                        variant="default"
                        size="sm"
                        onClick={() => handlePost(adj.id)}
                        disabled={isPosting}
                        className="h-8 px-2 text-xs"
                      >
                        Post
                      </Button>
                    )}
                  </TableCell>
                </TableRow>
              ))
            )}
          </TableBody>
        </Table>
      </div>

      {/* Create Dialog */}
      <Dialog open={createDialogOpen} onOpenChange={setCreateDialogOpen}>
        <DialogContent
          className="w-[calc(100vw-2rem)] sm:w-full max-h-[90vh] flex flex-col p-0 overflow-x-hidden"
          style={{ maxWidth: "56rem" }}
        >
          <DialogHeader className="px-6 py-4 border-b shrink-0">
            <DialogTitle className="flex items-center gap-2">
              <Warehouse className="h-5 w-5 text-primary" />
              New Stock Adjustment (भौतिक मौज्दात मिलान)
            </DialogTitle>
          </DialogHeader>

          <div className="flex-1 overflow-y-auto overflow-x-hidden px-6 py-4 space-y-4 text-xs sm:text-sm">
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 sm:gap-4">
              <div className="space-y-1.5">
                <Label className="text-xs">Warehouse (गोदाम)</Label>
                <Select value={formWarehouseId} onValueChange={setFormWarehouseId}>
                  <SelectTrigger className="h-10 w-full text-xs">
                    <SelectValue placeholder="Select warehouse" />
                  </SelectTrigger>
                  <SelectContent>
                    {warehouses.map((w) => (
                      <SelectItem key={w.id} value={String(w.id)}>
                        {w.name} ({w.code})
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-1.5">
                <Label className="text-xs">Adjustment Date</Label>
                <Input
                  type="date"
                  value={formDate}
                  onChange={(e) => setFormDate(e.target.value)}
                  className="h-10 w-full text-xs"
                />
              </div>

              <div className="space-y-1.5">
                <Label className="text-xs">Reason (कारण)</Label>
                <Select
                  value={formReason}
                  onValueChange={(v) => setFormReason(v as StockAdjustmentReason)}
                >
                  <SelectTrigger className="h-10 w-full text-xs">
                    <SelectValue placeholder="Select reason" />
                  </SelectTrigger>
                  <SelectContent>
                    {ADJUSTMENT_REASONS.map((r) => (
                      <SelectItem key={r} value={r}>
                        {ADJUSTMENT_REASON_LABELS[r]}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            </div>

            <div className="space-y-1.5">
              <Label className="text-xs">Notes / Audit Remarks</Label>
              <textarea
                placeholder="Explain reason for physical stock variance, count reference, etc."
                value={formNotes}
                onChange={(e) => setFormNotes(e.target.value)}
                rows={2}
                className="w-full rounded-md border border-input bg-background px-3 py-2 text-xs sm:text-sm focus:outline-none focus:ring-2 focus:ring-ring"
              />
            </div>

            {/* Line items */}
            <div className="border rounded-lg p-3 space-y-3 bg-muted/20">
              <div className="flex items-center justify-between gap-2">
                <span className="font-semibold text-xs">Adjustment Line Items</span>
                <Button variant="outline" size="sm" onClick={handleAddLine} className="min-h-[40px] text-xs">
                  <Plus className="h-3 w-3 mr-1" /> Add Item
                </Button>
              </div>

              {/* Desktop header */}
              <div className="hidden md:grid md:grid-cols-[minmax(0,2fr)_minmax(0,1.4fr)_80px_100px_96px] gap-3 items-center whitespace-nowrap text-[11px] text-muted-foreground font-medium">
                <div className="min-w-0">Item (SKU / Name)</div>
                <div className="min-w-0">Type</div>
                <div className="min-w-0 text-right">Quantity</div>
                <div className="min-w-0 text-right">Unit Cost (NPR)</div>
                <div className="min-w-0 text-right">Total / Remove</div>
              </div>

              <div className="space-y-2">
                {lines.map((line, idx) => (
                  <div key={idx}>
                    {/* Mobile card */}
                    <div className="md:hidden rounded-lg border p-3 space-y-3 bg-card">
                      <div className="flex items-start justify-between gap-2">
                        <div className="flex-1 space-y-1.5">
                          <Label className="text-[11px]">Item (SKU / Name)</Label>
                          <Select
                            value={line.itemId}
                            onValueChange={(v) => handleLineItemChange(idx, v)}
                          >
                            <SelectTrigger className="h-10 w-full text-xs">
                              <SelectValue placeholder="Select item" />
                            </SelectTrigger>
                            <SelectContent className="max-h-60">
                              {items.map((it) => (
                                <SelectItem key={it.id} value={String(it.id)}>
                                  {it.sku} - {it.nameEn}
                                </SelectItem>
                              ))}
                            </SelectContent>
                          </Select>
                        </div>
                        {lines.length > 1 && (
                          <Button
                            variant="ghost"
                            size="icon"
                            onClick={() => handleRemoveLine(idx)}
                            className="h-9 w-9 text-red-500 hover:text-red-700 shrink-0"
                          >
                            <Trash2 className="h-4 w-4" />
                          </Button>
                        )}
                      </div>

                      <div className="space-y-1.5">
                        <Label className="text-[11px]">Type</Label>
                        <Select
                          value={line.adjustmentType}
                          onValueChange={(v) =>
                            setLines((prev) =>
                              prev.map((l, i) => (i === idx ? { ...l, adjustmentType: v as AdjustmentType } : l))
                            )
                          }
                        >
                          <SelectTrigger className="h-10 w-full text-xs font-semibold">
                            <SelectValue />
                          </SelectTrigger>
                          <SelectContent>
                            <SelectItem value="DECREASE" className="text-red-600 font-medium">
                              - Decrease (Loss / Shrinkage)
                            </SelectItem>
                            <SelectItem value="INCREASE" className="text-emerald-600 font-medium">
                              + Increase (Found / Surplus)
                            </SelectItem>
                          </SelectContent>
                        </Select>
                      </div>

                      <div className="grid grid-cols-2 gap-3">
                        <div className="space-y-1.5">
                          <Label className="text-[11px]">Quantity</Label>
                          <Input
                            type="number"
                            min="0.0001"
                            step="any"
                            value={line.quantity}
                            onChange={(e) =>
                              setLines((prev) =>
                                prev.map((l, i) => (i === idx ? { ...l, quantity: e.target.value } : l))
                              )
                            }
                            className="h-10 w-full text-xs text-right"
                          />
                        </div>
                        <div className="space-y-1.5">
                          <Label className="text-[11px]">Unit Cost (NPR)</Label>
                          <Input
                            type="number"
                            min="0"
                            step="any"
                            value={line.unitCost}
                            onChange={(e) =>
                              setLines((prev) =>
                                prev.map((l, i) => (i === idx ? { ...l, unitCost: e.target.value } : l))
                              )
                            }
                            className="h-10 w-full text-xs text-right font-mono"
                          />
                        </div>
                      </div>

                      <div className="text-right text-xs font-mono font-semibold tabular-nums">
                        Line Total: NPR {(Number(line.quantity || 0) * Number(line.unitCost || 0)).toFixed(2)}
                      </div>
                    </div>

                    {/* Desktop row */}
                    <div className="hidden md:grid md:grid-cols-[minmax(0,2fr)_minmax(0,1.4fr)_80px_100px_96px] gap-3 items-center min-w-0">
                      <div className="space-y-1.5 min-w-0">
                        <Label className="md:hidden text-[11px]">Item (SKU / Name)</Label>
                        <Select
                          value={line.itemId}
                          onValueChange={(v) => handleLineItemChange(idx, v)}
                        >
                          <SelectTrigger className="h-10 w-full text-xs">
                            <SelectValue placeholder="Select item" />
                          </SelectTrigger>
                          <SelectContent className="max-h-60">
                            {items.map((it) => (
                              <SelectItem key={it.id} value={String(it.id)}>
                                {it.sku} - {it.nameEn}
                              </SelectItem>
                            ))}
                          </SelectContent>
                        </Select>
                      </div>

                      <div className="space-y-1.5 min-w-0">
                        <Label className="md:hidden text-[11px]">Type</Label>
                        <Select
                          value={line.adjustmentType}
                          onValueChange={(v) =>
                            setLines((prev) =>
                              prev.map((l, i) => (i === idx ? { ...l, adjustmentType: v as AdjustmentType } : l))
                            )
                          }
                        >
                          <SelectTrigger className="h-10 w-full text-xs font-semibold">
                            <SelectValue />
                          </SelectTrigger>
                          <SelectContent>
                            <SelectItem value="DECREASE" className="text-red-600 font-medium">
                              - Decrease (Loss / Shrinkage)
                            </SelectItem>
                            <SelectItem value="INCREASE" className="text-emerald-600 font-medium">
                              + Increase (Found / Surplus)
                            </SelectItem>
                          </SelectContent>
                        </Select>
                      </div>

                      <div className="space-y-1.5 min-w-0 text-right">
                        <Label className="md:hidden text-[11px]">Quantity</Label>
                        <Input
                          type="number"
                          min="0.0001"
                          step="any"
                          value={line.quantity}
                          onChange={(e) =>
                            setLines((prev) =>
                              prev.map((l, i) => (i === idx ? { ...l, quantity: e.target.value } : l))
                            )
                          }
                          className="h-10 w-full text-xs text-right"
                        />
                      </div>

                      <div className="space-y-1.5 min-w-0 text-right">
                        <Label className="md:hidden text-[11px]">Unit Cost (NPR)</Label>
                        <Input
                          type="number"
                          min="0"
                          step="any"
                          value={line.unitCost}
                          onChange={(e) =>
                            setLines((prev) =>
                              prev.map((l, i) => (i === idx ? { ...l, unitCost: e.target.value } : l))
                            )
                          }
                          className="h-10 w-full text-xs text-right font-mono"
                        />
                      </div>

                      <div className="flex items-center justify-end gap-1 min-w-0">
                        <span className="font-mono text-xs font-semibold tabular-nums">
                          {(Number(line.quantity || 0) * Number(line.unitCost || 0)).toFixed(2)}
                        </span>
                        {lines.length > 1 && (
                          <Button
                            variant="ghost"
                            size="icon"
                            onClick={() => handleRemoveLine(idx)}
                            className="h-8 w-8 text-red-500 hover:text-red-700"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </Button>
                        )}
                      </div>
                    </div>
                  </div>
                ))}
              </div>

              {/* Summary bar */}
              <div className="flex flex-wrap items-center justify-between gap-2 border-t pt-3 text-xs">
                <span>Total Items: <span className="font-semibold">{lines.length}</span></span>
                <span>Net Quantity: <span className="font-semibold tabular-nums">{totalQty.toFixed(4)}</span></span>
                <span className="tabular-nums font-semibold">Total Cost Impact: NPR {totalCost.toLocaleString(undefined, { minimumFractionDigits: 2 })}</span>
              </div>
            </div>
          </div>

          <DialogFooter className="px-6 py-4 border-t shrink-0 flex-col-reverse sm:flex-row sm:justify-end gap-2">
            <Button variant="outline" onClick={() => setCreateDialogOpen(false)} className="w-full sm:w-auto min-h-[42px]">
              Cancel
            </Button>
            <Button
              variant="secondary"
              disabled={isCreating}
              onClick={() => handleSubmitCreate(false)}
              className="w-full sm:w-auto min-h-[42px]"
            >
              Save as Draft
            </Button>
            <Button
              variant="default"
              disabled={isCreating}
              onClick={() => handleSubmitCreate(true)}
              className="w-full sm:w-auto min-h-[42px]"
            >
              Save & Post to Stock
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* View Detail Dialog */}
      <Dialog open={!!viewAdjustment} onOpenChange={(open) => !open && setViewAdjustment(null)}>
        <DialogContent className="max-w-2xl max-h-[85vh] overflow-y-auto">
          {viewAdjustment && (
            <div className="space-y-4">
              <DialogHeader>
                <DialogTitle className="flex items-center justify-between">
                  <span className="font-mono text-lg font-bold">{viewAdjustment.adjustmentNumber}</span>
                  <Badge variant={viewAdjustment.status === "POSTED" ? "default" : "outline"}>
                    {viewAdjustment.status}
                  </Badge>
                </DialogTitle>
              </DialogHeader>

              <div className="grid grid-cols-2 gap-3 text-xs bg-muted/40 p-3 rounded-lg">
                <div>
                  <span className="text-muted-foreground">Warehouse:</span>{" "}
                  <span className="font-semibold">{viewAdjustment.warehouseName}</span>
                </div>
                <div>
                  <span className="text-muted-foreground">Date:</span>{" "}
                  <span className="font-semibold">{viewAdjustment.adjustmentDate}</span>
                </div>
                <div>
                  <span className="text-muted-foreground">Reason:</span>{" "}
                  <span className="font-semibold">{ADJUSTMENT_REASON_LABELS[viewAdjustment.reason]}</span>
                </div>
                <div>
                  <span className="text-muted-foreground">Total Cost:</span>{" "}
                  <span className="font-mono font-bold text-primary">
                    NPR {Number(viewAdjustment.totalCost || 0).toLocaleString(undefined, { minimumFractionDigits: 2 })}
                  </span>
                </div>
                {viewAdjustment.notes && (
                  <div className="col-span-2">
                    <span className="text-muted-foreground">Remarks:</span> {viewAdjustment.notes}
                  </div>
                )}
              </div>

              <div className="border rounded-md overflow-hidden">
                <Table>
                  <TableHeader>
                    <TableRow className="bg-muted/50">
                      <TableHead className="text-xs">Item</TableHead>
                      <TableHead className="text-xs">Type</TableHead>
                      <TableHead className="text-right text-xs">Quantity</TableHead>
                      <TableHead className="text-right text-xs">Cost</TableHead>
                      <TableHead className="text-right text-xs">Total</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {viewAdjustment.lines?.map((line, idx) => (
                      <TableRow key={idx}>
                        <TableCell className="text-xs font-medium">
                          {line.itemSku} - {line.itemName}
                        </TableCell>
                        <TableCell>
                          {line.adjustmentType === "DECREASE" ? (
                            <span className="inline-flex items-center text-red-600 font-medium text-xs">
                              <ArrowDownRight className="h-3 w-3 mr-0.5" /> Decrease
                            </span>
                          ) : (
                            <span className="inline-flex items-center text-emerald-600 font-medium text-xs">
                              <ArrowUpRight className="h-3 w-3 mr-0.5" /> Increase
                            </span>
                          )}
                        </TableCell>
                        <TableCell className="text-right font-mono text-xs">{line.quantity}</TableCell>
                        <TableCell className="text-right font-mono text-xs">{line.unitCost?.toFixed(2)}</TableCell>
                        <TableCell className="text-right font-mono font-semibold text-xs">
                          {line.lineTotal?.toFixed(2)}
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </div>

              <DialogFooter className="gap-2">
                {viewAdjustment.status === "DRAFT" && (
                  <>
                    <Button variant="destructive" size="sm" onClick={() => handleCancel(viewAdjustment.id)}>
                      Cancel Adjustment
                    </Button>
                    <Button variant="default" size="sm" onClick={() => handlePost(viewAdjustment.id)}>
                      Post to Stock Ledger
                    </Button>
                  </>
                )}
                <Button variant="outline" size="sm" onClick={() => setViewAdjustment(null)}>
                  Close
                </Button>
              </DialogFooter>
            </div>
          )}
        </DialogContent>
      </Dialog>
    </div>
  );
}
