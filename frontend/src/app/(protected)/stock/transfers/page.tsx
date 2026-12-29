"use client";

import * as React from "react";
import {
  Plus,
  Search,
  ArrowRightLeft,
  Truck,
  CheckCircle2,
  XCircle,
  Warehouse,
  Eye,
  Trash2,
} from "lucide-react";
import {
  useGetStockTransfersQuery,
  useCreateStockTransferMutation,
  useDispatchStockTransferMutation,
  useReceiveStockTransferMutation,
  useCancelStockTransferMutation,
  type StockTransfer,
  type StockTransferStatus,
} from "@/services/stock-transfer.service";
import { useGetActiveWarehousesQuery } from "@/services/warehouse.service";
import { useGetActiveItemsQuery } from "@/services/item.service";
import { useAppSelector } from "@/store/hooks";
import { useGetUnitsQuery } from "@/services/unit.service";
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

export default function StockTransfersPage() {
  const [page] = React.useState(0);
  const [searchTerm, setSearchTerm] = React.useState("");
  const [selectedSourceWh, setSelectedSourceWh] = React.useState<string>("ALL");
  const [selectedDestWh, setSelectedDestWh] = React.useState<string>("ALL");
  const [selectedStatus, setSelectedStatus] = React.useState<string>("ALL");

  const [createDialogOpen, setCreateDialogOpen] = React.useState(false);
  const [viewTransfer, setViewTransfer] = React.useState<StockTransfer | null>(null);

  const { data: transferData, isLoading, isFetching } = useGetStockTransfersQuery({
    page,
    size: 20,
    sort: "createdAt,desc",
    sourceWarehouseId: selectedSourceWh !== "ALL" ? Number(selectedSourceWh) : undefined,
    destinationWarehouseId: selectedDestWh !== "ALL" ? Number(selectedDestWh) : undefined,
    status: selectedStatus !== "ALL" ? (selectedStatus as StockTransferStatus) : undefined,
    term: searchTerm || undefined,
  });

  const activeBranchId = useAppSelector((state) => state.branch.activeBranchId);
  const userRoles = useAppSelector((state) => state.auth.user?.roles ?? []);
  const isCompanyWideAdmin = userRoles.some((r) =>
    ["SUPER_ADMIN", "TENANT_ADMIN", "OWNER"].includes(r.replace(/^ROLE_/, "").toUpperCase())
  );

  const { data: branchWarehouses } = useGetActiveWarehousesQuery(undefined, {
    skip: !activeBranchId,
  });
  const { data: allWarehouses } = useGetActiveWarehousesQuery(
    { includeAllBranches: true },
    { skip: !isCompanyWideAdmin }
  );
  const sourceWarehouses = branchWarehouses ?? [];
  const destWarehouses = isCompanyWideAdmin ? (allWarehouses ?? sourceWarehouses) : sourceWarehouses;
  const { data: itemsData } = useGetActiveItemsQuery({ size: 200 });
  const { data: unitsData } = useGetUnitsQuery();

  const [createTransfer, { isLoading: isCreating }] = useCreateStockTransferMutation();
  const [dispatchTransfer, { isLoading: isDispatching }] = useDispatchStockTransferMutation();
  const [receiveTransfer, { isLoading: isReceiving }] = useReceiveStockTransferMutation();
  const [cancelTransfer, { isLoading: isCancelling }] = useCancelStockTransferMutation();

  const [formSourceWh, setFormSourceWh] = React.useState<string>("");
  const [formDestWh, setFormDestWh] = React.useState<string>("");
  const [formDate, setFormDate] = React.useState<string>(
    new Date().toISOString().substring(0, 10)
  );
  const [formNotes, setFormNotes] = React.useState("");
  const [lines, setLines] = React.useState<
    {
      itemId: string;
      uomId: string;
      requestedQuantity: string;
      notes: string;
    }[]
  >([
    {
      itemId: "",
      uomId: "",
      requestedQuantity: "1",
      notes: "",
    },
  ]);

  const resetForm = () => {
    setFormSourceWh("");
    setFormDestWh("");
    setFormDate(new Date().toISOString().substring(0, 10));
    setFormNotes("");
    setLines([
      {
        itemId: "",
        uomId: "",
        requestedQuantity: "1",
        notes: "",
      },
    ]);
  };

  const handleAddLine = () => {
    setLines((prev) => [
      ...prev,
      {
        itemId: "",
        uomId: "",
        requestedQuantity: "1",
        notes: "",
      },
    ]);
  };

  const handleRemoveLine = (index: number) => {
    if (lines.length === 1) return;
    setLines((prev) => prev.filter((_, i) => i !== index));
  };

  const handleItemSelect = (index: number, itemIdStr: string) => {
    const item = itemsData?.content.find((it) => it.id === Number(itemIdStr));
    setLines((prev) =>
      prev.map((l, i) => {
        if (i === index) {
          return {
            ...l,
            itemId: itemIdStr,
            uomId: item?.uomId ? String(item.uomId) : l.uomId,
          };
        }
        return l;
      })
    );
  };

  const handleLineChange = (index: number, field: string, value: string) => {
    setLines((prev) =>
      prev.map((l, i) => (i === index ? { ...l, [field]: value } : l))
    );
  };

  const handleCreateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!formSourceWh || !formDestWh) {
      toast.error("Please select both source and destination warehouses");
      return;
    }
    if (formSourceWh === formDestWh) {
      toast.error("Source and destination warehouses cannot be the same");
      return;
    }

    const validLines = lines.filter((l) => l.itemId && Number(l.requestedQuantity) > 0);
    if (validLines.length === 0) {
      toast.error("Add at least one item line with quantity > 0");
      return;
    }

    try {
      await createTransfer({
        sourceWarehouseId: Number(formSourceWh),
        destinationWarehouseId: Number(formDestWh),
        transferDate: formDate,
        notes: formNotes || undefined,
        lines: validLines.map((l) => ({
          itemId: Number(l.itemId),
          uomId: Number(l.uomId) || 1,
          requestedQuantity: Number(l.requestedQuantity),
          notes: l.notes || undefined,
        })),
      }).unwrap();

      toast.success("Stock Transfer created successfully");
      setCreateDialogOpen(false);
      resetForm();
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to create stock transfer"));
    }
  };

  const handleDispatch = async (transfer: StockTransfer) => {
    if (!confirm(`Dispatch Transfer #${transfer.transferNumber}? Stock will be deducted from source warehouse.`)) {
      return;
    }
    try {
      await dispatchTransfer(transfer.id).unwrap();
      toast.success(`Transfer #${transfer.transferNumber} dispatched successfully`);
      if (viewTransfer?.id === transfer.id) setViewTransfer(null);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to dispatch transfer"));
    }
  };

  const handleReceive = async (transfer: StockTransfer) => {
    if (!confirm(`Receive Transfer #${transfer.transferNumber}? Goods will enter destination warehouse.`)) {
      return;
    }
    try {
      await receiveTransfer(transfer.id).unwrap();
      toast.success(`Transfer #${transfer.transferNumber} received successfully`);
      if (viewTransfer?.id === transfer.id) setViewTransfer(null);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to receive transfer"));
    }
  };

  const handleCancel = async (transfer: StockTransfer) => {
    const reason = prompt("Enter cancellation reason:");
    if (reason === null) return;
    try {
      await cancelTransfer({ id: transfer.id, reason }).unwrap();
      toast.success(`Transfer #${transfer.transferNumber} cancelled`);
      if (viewTransfer?.id === transfer.id) setViewTransfer(null);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to cancel transfer"));
    }
  };

  const getStatusBadge = (status: StockTransferStatus) => {
    switch (status) {
      case "DRAFT":
        return <Badge variant="secondary">Draft (मस्यौदा)</Badge>;
      case "DISPATCHED":
        return <Badge className="bg-amber-600 text-white hover:bg-amber-700">In Transit (रवाना भएको)</Badge>;
      case "RECEIVED":
        return <Badge className="bg-emerald-600 text-white hover:bg-emerald-700">Received (प्राप्त)</Badge>;
      case "CANCELLED":
        return <Badge variant="destructive">Cancelled (रद्द)</Badge>;
    }
  };

  const totalLines = lines.length;
  const totalQty = lines.reduce((s, l) => s + Number(l.requestedQuantity || 0), 0);

  return (
    <div className="space-y-6 p-4 sm:p-6 lg:p-8">
      {/* Page header */}
      <div className="flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <ListPageHeader
          title="Stock Transfers (गोदाम स्थानान्तरण)"
          description="Transfer inventory between branches and warehouses with dispatch and receipt tracking"
          count={transferData?.totalElements}
          countLabel="Transfers"
          className="gap-3"
          actions={
            <Button
              onClick={() => {
                resetForm();
                setCreateDialogOpen(true);
              }}
              className="gap-1.5 shadow-sm w-full sm:w-auto min-h-[42px]"
            >
              <Plus className="h-4 w-4" />
              New Transfer (नयाँ स्थानान्तरण)
            </Button>
          }
        />
      </div>

      {/* Filters */}
      <Card className="border border-border shadow-sm">
        <CardContent className="p-4 flex flex-col sm:flex-row gap-3 items-start sm:items-center">
          <div className="relative w-full sm:max-w-sm">
            <Search className="absolute left-2.5 top-2.5 h-4 w-4 text-muted-foreground" />
            <Input
              placeholder="Search by transfer # or notes..."
              value={searchTerm}
              onChange={(e) => setSearchTerm(e.target.value)}
              className="pl-8 text-sm w-full h-10"
            />
          </div>

          <Select
            value={selectedSourceWh}
            onValueChange={setSelectedSourceWh}
          >
            <SelectTrigger className="h-10 w-full text-xs">
              <SelectValue placeholder="Source Warehouse" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="ALL">All Source Warehouses</SelectItem>
              {sourceWarehouses.map((w) => (
                <SelectItem key={w.id} value={String(w.id)}>
                  {w.name} ({w.code})
                </SelectItem>
              ))}
            </SelectContent>
          </Select>

          <Select value={selectedDestWh} onValueChange={setSelectedDestWh}>
            <SelectTrigger className="h-10 w-full text-xs">
              <SelectValue placeholder="Destination Warehouse" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="ALL">All Destination Warehouses</SelectItem>
              {destWarehouses.map((w) => (
                <SelectItem key={w.id} value={String(w.id)}>
                  {w.name} ({w.code})
                </SelectItem>
              ))}
            </SelectContent>
          </Select>

          <Select value={selectedStatus} onValueChange={setSelectedStatus}>
            <SelectTrigger className="h-10 w-full text-xs">
              <SelectValue placeholder="All Statuses" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="ALL">All Statuses</SelectItem>
              <SelectItem value="DRAFT">Draft</SelectItem>
              <SelectItem value="DISPATCHED">In Transit (Dispatched)</SelectItem>
              <SelectItem value="RECEIVED">Received</SelectItem>
              <SelectItem value="CANCELLED">Cancelled</SelectItem>
            </SelectContent>
          </Select>
        </CardContent>
      </Card>

      {/* Transfers List */}
      <Card className="border border-border shadow-sm overflow-hidden">
        {/* Mobile cards */}
        <div className="md:hidden p-3 space-y-3">
          {isLoading || isFetching ? (
            <p className="text-center py-8 text-muted-foreground">Loading stock transfers...</p>
          ) : transferData?.content.length === 0 ? (
            <div className="text-center py-12 text-muted-foreground space-y-2">
              <Truck className="h-8 w-8 mx-auto opacity-40" />
              <p className="font-medium">No stock transfers found.</p>
              <p className="text-xs">Create a new transfer to move goods between locations.</p>
            </div>
          ) : (
            transferData?.content.map((t) => (
              <Card key={t.id} className="p-3 space-y-2 border bg-card">
                <div className="flex items-center justify-between gap-2">
                  <div className="flex-1">
                    <span className="font-mono font-semibold text-primary text-sm">
                      {t.transferNumber}
                    </span>
                    <span className="text-xs text-muted-foreground ml-2">{t.transferDate}</span>
                  </div>
                  {getStatusBadge(t.status)}
                </div>
                <div className="text-xs text-muted-foreground space-y-1">
                  <div className="flex items-center gap-1">
                    <Warehouse className="h-3.5 w-3.5" />
                    <span className="font-medium">From:</span>{" "}
                    {t.sourceWarehouseName || `#${t.sourceWarehouseId}`}
                  </div>
                  <div className="flex items-center gap-1">
                    <ArrowRightLeft className="h-3.5 w-3.5 text-blue-500" />
                    <span className="font-medium">To:</span>{" "}
                    {t.destinationWarehouseName || `#${t.destinationWarehouseId}`}
                  </div>
                  <span>{t.lines?.length || 0} line(s)</span>
                </div>
                <div className="flex items-center justify-end gap-1.5 pt-2">
                  <Button
                    variant="ghost"
                    size="sm"
                    onClick={() => setViewTransfer(t)}
                    className="h-8 px-2 text-xs"
                  >
                    <Eye className="h-3.5 w-3.5 mr-1" /> View
                  </Button>
                  {t.status === "DRAFT" && (
                    <Button
                      variant="outline"
                      size="sm"
                      className="text-amber-600 border-amber-300 h-8 px-2 text-xs"
                      onClick={() => handleDispatch(t)}
                      disabled={isDispatching}
                    >
                      <Truck className="h-3.5 w-3.5 mr-1" /> Dispatch
                    </Button>
                  )}
                  {t.status === "DISPATCHED" && (
                    <Button
                      variant="outline"
                      size="sm"
                      className="text-emerald-600 border-emerald-300 h-8 px-2 text-xs"
                      onClick={() => handleReceive(t)}
                      disabled={isReceiving}
                    >
                      <CheckCircle2 className="h-3.5 w-3.5 mr-1" /> Receive
                    </Button>
                  )}
                  {(t.status === "DRAFT" || t.status === "DISPATCHED") && (
                    <Button
                      variant="ghost"
                      size="sm"
                      className="text-red-500 h-8 px-2 text-xs"
                      onClick={() => handleCancel(t)}
                      disabled={isCancelling}
                    >
                      <XCircle className="h-3.5 w-3.5" />
                    </Button>
                  )}
                </div>
              </Card>
            ))
          )}
        </div>

        {/* Desktop table */}
        <div className="hidden md:block overflow-x-auto rounded-xl border border-border bg-card shadow-sm">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Transfer #</TableHead>
                <TableHead>Date</TableHead>
                <TableHead className="w-48">Source Warehouse</TableHead>
                <TableHead className="w-48">Destination Warehouse</TableHead>
                <TableHead className="text-right w-20">Items</TableHead>
                <TableHead>Status</TableHead>
                <TableHead className="text-right w-32">Actions</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoading || isFetching ? (
                <TableRow>
                  <TableCell colSpan={7} className="text-center py-8 text-muted-foreground">
                    Loading stock transfers...
                  </TableCell>
                </TableRow>
              ) : transferData?.content.length === 0 ? (
                <TableRow>
                  <TableCell colSpan={7} className="text-center py-12 text-muted-foreground space-y-2">
                    <Truck className="h-8 w-8 mx-auto opacity-40" />
                    <p className="font-medium">No stock transfers found.</p>
                    <p className="text-xs">Create a new transfer to move goods between locations.</p>
                  </TableCell>
                </TableRow>
              ) : (
                transferData?.content.map((t) => (
                  <TableRow key={t.id} className="hover:bg-muted/40 transition-colors">
                    <TableCell className="font-mono font-semibold text-primary text-xs">
                      {t.transferNumber}
                    </TableCell>
                    <TableCell className="text-xs">{t.transferDate}</TableCell>
                    <TableCell className="text-xs font-medium">
                      {t.sourceWarehouseName || `#${t.sourceWarehouseId}`}
                    </TableCell>
                    <TableCell className="text-xs">
                      {t.destinationWarehouseName || `#${t.destinationWarehouseId}`}
                    </TableCell>
                    <TableCell className="text-right font-mono text-xs tabular-nums">
                      {t.lines?.length || 0}
                    </TableCell>
                    <TableCell className="text-xs">{getStatusBadge(t.status)}</TableCell>
                    <TableCell className="text-right space-x-1.5">
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => setViewTransfer(t)}
                        className="h-8 px-2 text-xs"
                      >
                        <Eye className="h-3.5 w-3.5 mr-1" /> View
                      </Button>
                      {t.status === "DRAFT" && (
                        <Button
                          variant="outline"
                          size="sm"
                          className="text-amber-600 border-amber-300 h-8 px-2 text-xs"
                          onClick={() => handleDispatch(t)}
                          disabled={isDispatching}
                        >
                          <Truck className="h-3.5 w-3.5 mr-1" /> Dispatch
                        </Button>
                      )}
                      {t.status === "DISPATCHED" && (
                        <Button
                          variant="outline"
                          size="sm"
                          className="text-emerald-600 border-emerald-300 h-8 px-2 text-xs"
                          onClick={() => handleReceive(t)}
                          disabled={isReceiving}
                        >
                          <CheckCircle2 className="h-3.5 w-3.5 mr-1" /> Receive
                        </Button>
                      )}
                      {(t.status === "DRAFT" || t.status === "DISPATCHED") && (
                        <Button
                          variant="ghost"
                          size="sm"
                          className="text-red-500 h-8 px-2 text-xs"
                          onClick={() => handleCancel(t)}
                          disabled={isCancelling}
                        >
                          <XCircle className="h-3.5 w-3.5" />
                        </Button>
                      )}
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </div>
      </Card>

      {/* Create Dialog */}
      <Dialog open={createDialogOpen} onOpenChange={setCreateDialogOpen}>
        <DialogContent
          className="w-[calc(100vw-2rem)] sm:w-full max-h-[90vh] flex flex-col p-0 overflow-x-hidden"
          style={{ maxWidth: "48rem" }}
        >
          <DialogHeader className="px-6 py-4 border-b shrink-0">
            <DialogTitle>New Stock Transfer (नयाँ गोदाम स्थानान्तरण)</DialogTitle>
          </DialogHeader>

          <form onSubmit={handleCreateSubmit} className="flex-1 overflow-y-auto overflow-x-hidden px-6 py-4 space-y-4 text-xs sm:text-sm">
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 sm:gap-4 items-end">
              <div className="space-y-1.5 min-w-0">
                <Label className="text-xs">Source Warehouse (पठाउने गोदाम) *</Label>
                <Select
                  value={formSourceWh}
                  onValueChange={setFormSourceWh}
                  required
>
                  <SelectTrigger className="h-10 w-full text-xs min-w-0">
                    <SelectValue placeholder="Select source" />
                  </SelectTrigger>
                  <SelectContent className="max-h-60">
                    {sourceWarehouses.map((w) => (
                      <SelectItem key={w.id} value={String(w.id)}>
                        {w.name} ({w.code})
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-1.5 min-w-0">
                <Label className="text-xs">Destination Warehouse (पाउने गोदाम) *</Label>
                <Select
                  value={formDestWh}
                  onValueChange={setFormDestWh}
                  required
>
                  <SelectTrigger className="h-10 w-full text-xs min-w-0">
                    <SelectValue placeholder="Select destination" />
                  </SelectTrigger>
                  <SelectContent className="max-h-60">
                    {destWarehouses.map((w) => (
                      <SelectItem key={w.id} value={String(w.id)}>
                        {w.name} ({w.code})
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-1.5 min-w-0">
                <Label className="text-xs">Transfer Date *</Label>
                <Input
                  type="date"
                  value={formDate}
                  onChange={(e) => setFormDate(e.target.value)}
                  required
                  className="h-10 w-full text-xs min-w-0"
                />
              </div>
            </div>

            <div className="space-y-1.5 min-w-0">
              <Label className="text-xs">Notes / Reason (कैफियत)</Label>
              <textarea
                placeholder="e.g., Branch replenishment, stock balancing"
                value={formNotes}
                onChange={(e) => setFormNotes(e.target.value)}
                rows={2}
                className="w-full rounded-md border border-input bg-background px-3 py-2 text-xs sm:text-sm focus:outline-none focus:ring-2 focus:ring-ring"
              />
            </div>

            {/* Transfer Items */}
            <div className="border rounded-lg p-3 space-y-3 bg-muted/20 min-w-0">
              <div className="flex items-center justify-between gap-2 min-w-0">
                <Label className="font-semibold text-xs">Items to Transfer</Label>
                <Button type="button" variant="outline" size="sm" onClick={handleAddLine} className="min-h-[40px] text-xs">
                  <Plus className="h-3 w-3 mr-1" /> Add Line
                </Button>
              </div>

              {/* Desktop header */}
              <div className="hidden md:grid md:grid-cols-[minmax(0,2.5fr)_minmax(0,1fr)_110px_40px] gap-3 items-center whitespace-nowrap text-[11px] text-muted-foreground font-medium min-w-0">
                <div className="min-w-0">Item</div>
                <div className="min-w-0">UOM</div>
                <div className="min-w-0 text-right">Quantity</div>
                <div className="min-w-0 text-right">Remove</div>
              </div>

              <div className="space-y-2">
                {lines.map((line, idx) => (
                  <div key={idx}>
                    {/* Mobile card */}
                    <div className="md:hidden rounded-lg border p-3 space-y-3 bg-card">
                      <div className="flex items-start justify-between gap-2">
                        <div className="flex-1 space-y-1.5 min-w-0">
                          <Label className="text-[11px] text-muted-foreground">Item</Label>
                          <Select
                            value={line.itemId}
                            onValueChange={(val) => handleItemSelect(idx, val)}
                          >
                            <SelectTrigger className="h-10 w-full text-xs min-w-0">
                              <SelectValue placeholder="Select item" />
                            </SelectTrigger>
                            <SelectContent className="max-h-60">
                              {itemsData?.content?.map((it) => (
                                <SelectItem key={it.id} value={String(it.id)}>
                                  [{it.sku}] {it.nameEn}
                                </SelectItem>
                              ))}
                            </SelectContent>
                          </Select>
                        </div>
                        {lines.length > 1 && (
                          <Button
                            type="button"
                            variant="ghost"
                            size="icon"
                            onClick={() => handleRemoveLine(idx)}
                            disabled={lines.length === 1}
                            className="h-9 w-9 shrink-0 text-red-500 hover:text-red-700"
                          >
                            <Trash2 className="h-4 w-4" />
                          </Button>
                        )}
                      </div>

                      <div className="grid grid-cols-2 gap-3">
                        <div className="space-y-1.5">
                          <Label className="text-[11px] text-muted-foreground">UOM</Label>
                          <Select
                            value={line.uomId}
                            onValueChange={(val) => handleLineChange(idx, "uomId", val)}
                          >
                            <SelectTrigger className="h-10 w-full text-xs min-w-0">
                              <SelectValue placeholder="UOM" />
                            </SelectTrigger>
                            <SelectContent className="max-h-60">
                              {unitsData?.content?.map((u) => (
                                <SelectItem key={u.id} value={String(u.id)}>
                                  {u.code}
                                </SelectItem>
                              ))}
                            </SelectContent>
                          </Select>
                        </div>
                        <div className="space-y-1.5">
                          <Label className="text-[11px] text-muted-foreground">Quantity</Label>
                          <Input
                            type="number"
                            step="any"
                            min="0.01"
                            placeholder="Qty"
                            value={line.requestedQuantity}
                            onChange={(e) => handleLineChange(idx, "requestedQuantity", e.target.value)}
                            required
                            className="h-10 w-full text-xs text-right min-w-0"
                          />
                        </div>
                      </div>
                    </div>

                    {/* Desktop row */}
                    <div className="hidden md:grid md:grid-cols-[minmax(0,2.5fr)_minmax(0,1fr)_110px_40px] gap-3 items-center min-w-0">
                      <div className="space-y-1.5 min-w-0">
                        <Label className="md:hidden text-[11px] text-muted-foreground">Item</Label>
                        <Select
                          value={line.itemId}
                          onValueChange={(val) => handleItemSelect(idx, val)}
                                                  >
                          <SelectTrigger className="h-10 w-full text-xs min-w-0">
                            <SelectValue placeholder="Select item" />
                          </SelectTrigger>
                          <SelectContent className="max-h-60">
                            {itemsData?.content?.map((it) => (
                              <SelectItem key={it.id} value={String(it.id)}>
                                [{it.sku}] {it.nameEn}
                              </SelectItem>
                            ))}
                          </SelectContent>
                        </Select>
                      </div>

                      <div className="space-y-1.5 min-w-0">
                        <Label className="md:hidden text-[11px] text-muted-foreground">UOM</Label>
                        <Select
                          value={line.uomId}
                          onValueChange={(val) => handleLineChange(idx, "uomId", val)}
                                                  >
                          <SelectTrigger className="h-10 w-full text-xs min-w-0">
                            <SelectValue placeholder="UOM" />
                          </SelectTrigger>
                          <SelectContent className="max-h-60">
                            {unitsData?.content?.map((u) => (
                              <SelectItem key={u.id} value={String(u.id)}>
                                {u.code}
                              </SelectItem>
                            ))}
                          </SelectContent>
                        </Select>
                      </div>

                      <div className="space-y-1.5 min-w-0 text-right">
                        <Label className="md:hidden text-[11px] text-muted-foreground">Quantity</Label>
                        <Input
                          type="number"
                          step="any"
                          min="0.01"
                          placeholder="Qty"
                          value={line.requestedQuantity}
                          onChange={(e) => handleLineChange(idx, "requestedQuantity", e.target.value)}
                          required
                          className="h-10 w-full text-xs text-right tabular-nums min-w-0"
                        />
                      </div>

                      <div className="flex items-center justify-center min-w-0">
                        <Button
                          type="button"
                          variant="ghost"
                          size="icon"
                          onClick={() => handleRemoveLine(idx)}
                          disabled={lines.length === 1}
                          className="h-10 w-10 text-red-500 hover:text-red-700 disabled:opacity-50 disabled:pointer-events-none"
                        >
                          <Trash2 className="h-4 w-4" />
                        </Button>
                      </div>
                    </div>
                  </div>
                ))}
              </div>

              {/* Summary strip */}
              <div className="flex flex-wrap items-center justify-between gap-2 border-t pt-3 text-xs min-w-0">
                <span>Total Lines: <span className="font-semibold">{totalLines}</span></span>
                <span className="tabular-nums font-semibold">Total Quantity: {totalQty.toFixed(2)}</span>
              </div>
            </div>

            <DialogFooter className="px-6 py-4 border-t shrink-0 flex-col-reverse sm:flex-row sm:justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setCreateDialogOpen(false)}
                className="w-full sm:w-auto min-h-[42px]"
              >
                Cancel
              </Button>
              <Button
                type="submit"
                disabled={isCreating}
                className="w-full sm:w-auto min-h-[42px]"
              >
                {isCreating ? "Saving..." : "Create Transfer"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* View Transfer Details Dialog */}
      <Dialog open={!!viewTransfer} onOpenChange={(open) => !open && setViewTransfer(null)}>
        <DialogContent className="max-w-2xl max-h-[90vh] overflow-y-auto">
          {viewTransfer && (
            <div className="space-y-4">
              <DialogHeader>
                <DialogTitle className="flex items-center justify-between">
                  <span>Transfer #{viewTransfer.transferNumber}</span>
                  {getStatusBadge(viewTransfer.status)}
                </DialogTitle>
              </DialogHeader>

              <div className="grid grid-cols-2 gap-4 text-sm bg-muted/30 p-3 rounded-md">
                <div>
                  <span className="text-muted-foreground">Source Warehouse: </span>
                  <span className="font-semibold">{viewTransfer.sourceWarehouseName}</span>
                </div>
                <div>
                  <span className="text-muted-foreground">Destination Warehouse: </span>
                  <span className="font-semibold">{viewTransfer.destinationWarehouseName}</span>
                </div>
                <div>
                  <span className="text-muted-foreground">Date: </span>
                  <span className="font-semibold">{viewTransfer.transferDate}</span>
                </div>
                <div>
                  <span className="text-muted-foreground">Notes: </span>
                  <span>{viewTransfer.notes || "-"}</span>
                </div>
                {viewTransfer.dispatchedAt && (
                  <div>
                    <span className="text-muted-foreground">Dispatched At: </span>
                    <span>{new Date(viewTransfer.dispatchedAt).toLocaleString()} ({viewTransfer.dispatchedBy})</span>
                  </div>
                )}
                {viewTransfer.receivedAt && (
                  <div>
                    <span className="text-muted-foreground">Received At: </span>
                    <span>{new Date(viewTransfer.receivedAt).toLocaleString()} ({viewTransfer.receivedBy})</span>
                  </div>
                )}
                {viewTransfer.cancellationReason && (
                  <div className="col-span-2 text-red-600">
                    <span className="font-semibold">Cancellation Reason: </span>
                    <span>{viewTransfer.cancellationReason}</span>
                  </div>
                )}
              </div>

              <div>
                <h4 className="font-semibold text-sm mb-2">Transferred Items</h4>
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>#</TableHead>
                      <TableHead>SKU / Name</TableHead>
                      <TableHead>UOM</TableHead>
                      <TableHead className="text-right">Req Qty</TableHead>
                      <TableHead className="text-right">Dispatched</TableHead>
                      <TableHead className="text-right">Received</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {viewTransfer.lines.map((l) => (
                      <TableRow key={l.lineNumber}>
                        <TableCell>{l.lineNumber}</TableCell>
                        <TableCell>
                          <div className="font-medium">{l.itemName}</div>
                          <div className="text-xs text-muted-foreground">{l.itemSku}</div>
                        </TableCell>
                        <TableCell>{l.uomCode}</TableCell>
                        <TableCell className="text-right font-medium">{l.requestedQuantity}</TableCell>
                        <TableCell className="text-right">{l.dispatchedQuantity ?? "-"}</TableCell>
                        <TableCell className="text-right">{l.receivedQuantity ?? "-"}</TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </div>

              <DialogFooter className="flex items-center justify-between gap-2">
                <div>
                  {(viewTransfer.status === "DRAFT" || viewTransfer.status === "DISPATCHED") && (
                    <Button
                      variant="destructive"
                      size="sm"
                      onClick={() => handleCancel(viewTransfer)}
                      disabled={isCancelling}
                    >
                      Cancel Transfer
                    </Button>
                  )}
                </div>

                <div className="flex gap-2">
                  {viewTransfer.status === "DRAFT" && (
                    <Button
                      variant="outline"
                      className="text-amber-600 border-amber-300"
                      onClick={() => handleDispatch(viewTransfer)}
                      disabled={isDispatching}
                    >
                      <Truck className="h-4 w-4 mr-1" />
                      Dispatch Stock
                    </Button>
                  )}

                  {viewTransfer.status === "DISPATCHED" && (
                    <Button
                      variant="outline"
                      className="text-emerald-600 border-emerald-300"
                      onClick={() => handleReceive(viewTransfer)}
                      disabled={isReceiving}
                    >
                      <CheckCircle2 className="h-4 w-4 mr-1" />
                      Receive Stock
                    </Button>
                  )}

                  <Button variant="outline" onClick={() => setViewTransfer(null)}>
                    Close
                  </Button>
                </div>
              </DialogFooter>
            </div>
          )}
        </DialogContent>
      </Dialog>
    </div>
  );
}
