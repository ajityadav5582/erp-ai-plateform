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

  // Queries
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

  // Create Form State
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

  return (
    <div className="space-y-6">
      <ListPageHeader
        title="Stock Transfers (गोदाम स्थानान्तरण)"
        description="Transfer inventory between branches and warehouses with dispatch and receipt tracking"
        count={transferData?.totalElements}
        countLabel="Transfers"
        actions={
          <Button
            onClick={() => {
              resetForm();
              setCreateDialogOpen(true);
            }}
            className="gap-1.5 shadow-sm"
          >
            <Plus className="h-4 w-4" />
            New Transfer (नयाँ स्थानान्तरण)
          </Button>
        }
      />

      {/* Filters */}
      <Card>
        <CardContent className="pt-6">
          <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
            <div className="relative">
              <Search className="absolute left-3 top-2.5 h-4 w-4 text-muted-foreground" />
              <Input
                placeholder="Search by transfer # or notes..."
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
                className="pl-9"
              />
            </div>

            <Select value={selectedSourceWh} onValueChange={setSelectedSourceWh}>
              <SelectTrigger>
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
              <SelectTrigger>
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
              <SelectTrigger>
                <SelectValue placeholder="Status" />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="ALL">All Statuses</SelectItem>
                <SelectItem value="DRAFT">Draft</SelectItem>
                <SelectItem value="DISPATCHED">In Transit (Dispatched)</SelectItem>
                <SelectItem value="RECEIVED">Received</SelectItem>
                <SelectItem value="CANCELLED">Cancelled</SelectItem>
              </SelectContent>
            </Select>
          </div>
        </CardContent>
      </Card>

      {/* Transfers List */}
      <Card>
        <CardContent className="p-0">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Transfer #</TableHead>
                <TableHead>Date</TableHead>
                <TableHead>Source Warehouse</TableHead>
                <TableHead>Destination Warehouse</TableHead>
                <TableHead>Items</TableHead>
                <TableHead>Status</TableHead>
                <TableHead className="text-right">Actions</TableHead>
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
                  <TableCell colSpan={7} className="text-center py-8 text-muted-foreground">
                    No stock transfers found. Create a new transfer to move goods between locations.
                  </TableCell>
                </TableRow>
              ) : (
                transferData?.content.map((t) => (
                  <TableRow key={t.id}>
                    <TableCell className="font-semibold">{t.transferNumber}</TableCell>
                    <TableCell>{t.transferDate}</TableCell>
                    <TableCell className="flex items-center gap-1.5">
                      <Warehouse className="h-4 w-4 text-muted-foreground" />
                      {t.sourceWarehouseName || `#${t.sourceWarehouseId}`}
                    </TableCell>
                    <TableCell>
                      <div className="flex items-center gap-1.5">
                        <ArrowRightLeft className="h-4 w-4 text-blue-500" />
                        {t.destinationWarehouseName || `#${t.destinationWarehouseId}`}
                      </div>
                    </TableCell>
                    <TableCell>
                      {t.lines?.length || 0} line(s)
                    </TableCell>
                    <TableCell>{getStatusBadge(t.status)}</TableCell>
                    <TableCell className="text-right">
                      <div className="flex items-center justify-end gap-1">
                        <Button
                          variant="ghost"
                          size="sm"
                          onClick={() => setViewTransfer(t)}
                          title="View Details"
                        >
                          <Eye className="h-4 w-4" />
                        </Button>

                        {t.status === "DRAFT" && (
                          <Button
                            variant="outline"
                            size="sm"
                            className="text-amber-600 border-amber-300 hover:bg-amber-50"
                            onClick={() => handleDispatch(t)}
                            disabled={isDispatching}
                          >
                            <Truck className="h-4 w-4 mr-1" />
                            Dispatch
                          </Button>
                        )}

                        {t.status === "DISPATCHED" && (
                          <Button
                            variant="outline"
                            size="sm"
                            className="text-emerald-600 border-emerald-300 hover:bg-emerald-50"
                            onClick={() => handleReceive(t)}
                            disabled={isReceiving}
                          >
                            <CheckCircle2 className="h-4 w-4 mr-1" />
                            Receive
                          </Button>
                        )}

                        {(t.status === "DRAFT" || t.status === "DISPATCHED") && (
                          <Button
                            variant="ghost"
                            size="sm"
                            className="text-red-500 hover:bg-red-50"
                            onClick={() => handleCancel(t)}
                            disabled={isCancelling}
                            title="Cancel Transfer"
                          >
                            <XCircle className="h-4 w-4" />
                          </Button>
                        )}
                      </div>
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </CardContent>
      </Card>

      {/* Create Dialog */}
      <Dialog open={createDialogOpen} onOpenChange={setCreateDialogOpen}>
        <DialogContent className="max-w-3xl max-h-[90vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>New Stock Transfer (नयाँ गोदाम स्थानान्तरण)</DialogTitle>
          </DialogHeader>
          <form onSubmit={handleCreateSubmit} className="space-y-4">
            <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
              <div className="space-y-2">
                <Label>Source Warehouse (पठाउने गोदाम) *</Label>
                <Select value={formSourceWh} onValueChange={setFormSourceWh} required>
                  <SelectTrigger>
                    <SelectValue placeholder="Select Source Warehouse" />
                  </SelectTrigger>
                  <SelectContent>
                    {sourceWarehouses.map((w) => (
                      <SelectItem key={w.id} value={String(w.id)}>
                        {w.name} ({w.code})
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-2">
                <Label>Destination Warehouse (पाउने गोदाम) *</Label>
                <Select value={formDestWh} onValueChange={setFormDestWh} required>
                  <SelectTrigger>
                    <SelectValue placeholder="Select Destination Warehouse" />
                  </SelectTrigger>
                  <SelectContent>
                    {destWarehouses.map((w) => (
                      <SelectItem key={w.id} value={String(w.id)}>
                        {w.name} ({w.code})
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-2">
                <Label>Transfer Date *</Label>
                <Input
                  type="date"
                  value={formDate}
                  onChange={(e) => setFormDate(e.target.value)}
                  required
                />
              </div>
            </div>

            <div className="space-y-2">
              <Label>Notes / Reason (कैफियत)</Label>
              <Input
                placeholder="e.g., Branch replenishment, stock balancing"
                value={formNotes}
                onChange={(e) => setFormNotes(e.target.value)}
              />
            </div>

            {/* Transfer Items */}
            <div className="space-y-2">
              <div className="flex items-center justify-between">
                <Label className="font-semibold">Items to Transfer</Label>
                <Button type="button" variant="outline" size="sm" onClick={handleAddLine}>
                  <Plus className="h-4 w-4 mr-1" /> Add Line
                </Button>
              </div>

              <div className="border rounded-md p-3 space-y-3 bg-muted/20">
                {lines.map((line, idx) => (
                  <div key={idx} className="flex items-center gap-3">
                    <div className="flex-1">
                      <Select
                        value={line.itemId}
                        onValueChange={(val) => handleItemSelect(idx, val)}
                      >
                        <SelectTrigger>
                          <SelectValue placeholder="Select Item" />
                        </SelectTrigger>
                        <SelectContent>
                          {itemsData?.content?.map((it) => (
                            <SelectItem key={it.id} value={String(it.id)}>
                              [{it.sku}] {it.nameEn}
                            </SelectItem>
                          ))}
                        </SelectContent>
                      </Select>
                    </div>

                    <div className="w-28">
                      <Select
                        value={line.uomId}
                        onValueChange={(val) => handleLineChange(idx, "uomId", val)}
                      >
                        <SelectTrigger>
                          <SelectValue placeholder="UOM" />
                        </SelectTrigger>
                        <SelectContent>
                          {unitsData?.content?.map((u) => (
                            <SelectItem key={u.id} value={String(u.id)}>
                              {u.code}
                            </SelectItem>
                          ))}
                        </SelectContent>
                      </Select>
                    </div>

                    <div className="w-28">
                      <Input
                        type="number"
                        step="any"
                        min="0.01"
                        placeholder="Qty"
                        value={line.requestedQuantity}
                        onChange={(e) => handleLineChange(idx, "requestedQuantity", e.target.value)}
                        required
                      />
                    </div>

                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      onClick={() => handleRemoveLine(idx)}
                      disabled={lines.length === 1}
                      className="text-red-500"
                    >
                      <Trash2 className="h-4 w-4" />
                    </Button>
                  </div>
                ))}
              </div>
            </div>

            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => setCreateDialogOpen(false)}>
                Cancel
              </Button>
              <Button type="submit" disabled={isCreating}>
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

              <DialogFooter className="flex items-center justify-between">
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
