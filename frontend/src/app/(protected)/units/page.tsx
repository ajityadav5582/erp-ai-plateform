"use client";

import { useState } from "react";
import {
  Ruler,
  Plus,
  Search,
  RefreshCw,
  MoreVertical,
  Eye,
  Pencil,
  Trash2,
  CheckCircle2,
  PauseCircle,
  ChevronLeft,
  ChevronRight,
  Download,
  Loader2,
} from "lucide-react";
import {
  useGetUnitsQuery,
  useGetUnitQuery,
  useActivateUnitMutation,
  useDeactivateUnitMutation,
  useCreateUnitMutation,
  formatUnitDimension,
  type Unit,
} from "@/services/unit.service";
import { UnitStatusBadge } from "@/components/units/unit-status-badge";
import { Avatar, AvatarFallback } from "@/components/ui/avatar";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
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
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";
import dynamic from "next/dynamic";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Checkbox } from "@/components/ui/checkbox";
import { Label } from "@/components/ui/label";

/**
 * Code-split modals. These components stay closed for the whole time this
 * list is on screen, so keeping them out of the initial payload lets the page
 * become interactive without parsing them. `loading: () => null` matches the
 * closed state, so opening one causes no layout shift.
 */
const CreateUnitDialog = dynamic(
  () =>
    import("@/components/units/create-unit-dialog").then((mod) => ({
      default: mod.CreateUnitDialog,
    })),
  { ssr: false, loading: () => null }
);
const EditUnitDialog = dynamic(
  () =>
    import("@/components/units/edit-unit-dialog").then((mod) => ({
      default: mod.EditUnitDialog,
    })),
  { ssr: false, loading: () => null }
);
const UnitDetailsSheet = dynamic(
  () =>
    import("@/components/units/unit-details-sheet").then((mod) => ({
      default: mod.UnitDetailsSheet,
    })),
  { ssr: false, loading: () => null }
);
const DeleteUnitDialog = dynamic(
  () =>
    import("@/components/units/delete-unit-dialog").then((mod) => ({
      default: mod.DeleteUnitDialog,
    })),
  { ssr: false, loading: () => null }
);

// Standard units to seed with their base unit conversions
interface StandardUnit {
  name: string;
  code: string;
  dimension: "MASS" | "VOLUME" | "LENGTH" | "AREA" | "COUNT" | "TIME";
  symbol: string;
  decimalScale: number;
  isBaseUnit?: boolean;
  baseUnitCode?: string;
  conversionFactor?: number;
}

const STANDARD_UNITS: StandardUnit[] = [
  // Mass / Weight
  { name: "Kilogram", code: "KG", dimension: "MASS", symbol: "kg", decimalScale: 3, isBaseUnit: true },
  { name: "Gram", code: "G", dimension: "MASS", symbol: "g", decimalScale: 3, baseUnitCode: "KG", conversionFactor: 1000 },
  { name: "Milligram", code: "MG", dimension: "MASS", symbol: "mg", decimalScale: 3, baseUnitCode: "G", conversionFactor: 1000 },
  { name: "Pound", code: "LB", dimension: "MASS", symbol: "lb", decimalScale: 3, baseUnitCode: "KG", conversionFactor: 2.20462 },
  { name: "Ounce", code: "OZ", dimension: "MASS", symbol: "oz", decimalScale: 3, baseUnitCode: "LB", conversionFactor: 16 },
  { name: "Ton (Metric)", code: "TON", dimension: "MASS", symbol: "t", decimalScale: 3, baseUnitCode: "KG", conversionFactor: 1000 },
  { name: "Quintal", code: "QTL", dimension: "MASS", symbol: "q", decimalScale: 3, baseUnitCode: "KG", conversionFactor: 100 },

  // Volume / Liquid
  { name: "Litre", code: "LTR", dimension: "VOLUME", symbol: "L", decimalScale: 3, isBaseUnit: true },
  { name: "Millilitre", code: "ML", dimension: "VOLUME", symbol: "mL", decimalScale: 3, baseUnitCode: "LTR", conversionFactor: 1000 },
  { name: "Cubic Meter", code: "M3", dimension: "VOLUME", symbol: "m³", decimalScale: 3, baseUnitCode: "LTR", conversionFactor: 1000 },
  { name: "Gallon (US)", code: "GAL", dimension: "VOLUME", symbol: "gal", decimalScale: 3, baseUnitCode: "LTR", conversionFactor: 3.78541 },
  { name: "Pint (US)", code: "PT", dimension: "VOLUME", symbol: "pt", decimalScale: 3, baseUnitCode: "GAL", conversionFactor: 8 },

  // Length / Distance
  { name: "Meter", code: "MTR", dimension: "LENGTH", symbol: "m", decimalScale: 3, isBaseUnit: true },
  { name: "Centimeter", code: "CM", dimension: "LENGTH", symbol: "cm", decimalScale: 3, baseUnitCode: "MTR", conversionFactor: 100 },
  { name: "Millimeter", code: "MM", dimension: "LENGTH", symbol: "mm", decimalScale: 3, baseUnitCode: "CM", conversionFactor: 10 },
  { name: "Kilometer", code: "KM", dimension: "LENGTH", symbol: "km", decimalScale: 3, baseUnitCode: "MTR", conversionFactor: 1000 },
  { name: "Foot", code: "FT", dimension: "LENGTH", symbol: "ft", decimalScale: 3, baseUnitCode: "MTR", conversionFactor: 3.28084 },
  { name: "Inch", code: "IN", dimension: "LENGTH", symbol: "in", decimalScale: 3, baseUnitCode: "FT", conversionFactor: 12 },
  { name: "Yard", code: "YD", dimension: "LENGTH", symbol: "yd", decimalScale: 3, baseUnitCode: "FT", conversionFactor: 3 },

  // Area
  { name: "Square Meter", code: "SQM", dimension: "AREA", symbol: "m²", decimalScale: 3, isBaseUnit: true },
  { name: "Square Foot", code: "SQFT", dimension: "AREA", symbol: "ft²", decimalScale: 3, baseUnitCode: "SQM", conversionFactor: 10.7639 },
  { name: "Acre", code: "ACRE", dimension: "AREA", symbol: "ac", decimalScale: 3, baseUnitCode: "SQM", conversionFactor: 4046.86 },
  { name: "Hectare", code: "HA", dimension: "AREA", symbol: "ha", decimalScale: 3, baseUnitCode: "SQM", conversionFactor: 10000 },

  // Count / Quantity
  { name: "Piece", code: "PCS", dimension: "COUNT", symbol: "pcs", decimalScale: 0, isBaseUnit: true },
  { name: "Dozen", code: "DOZEN", dimension: "COUNT", symbol: "dz", decimalScale: 0, baseUnitCode: "PCS", conversionFactor: 12 },
  { name: "Packet", code: "PKT", dimension: "COUNT", symbol: "pkt", decimalScale: 0, baseUnitCode: "PCS", conversionFactor: 1 },
  { name: "Box", code: "BOX", dimension: "COUNT", symbol: "box", decimalScale: 0, baseUnitCode: "PCS", conversionFactor: 1 },
  { name: "Pack", code: "PACK", dimension: "COUNT", symbol: "pack", decimalScale: 0, baseUnitCode: "PCS", conversionFactor: 1 },
  { name: "Bundle", code: "BUNDLE", dimension: "COUNT", symbol: "bdl", decimalScale: 0, baseUnitCode: "PCS", conversionFactor: 1 },
  { name: "Pair", code: "PAIR", dimension: "COUNT", symbol: "pr", decimalScale: 0, baseUnitCode: "PCS", conversionFactor: 2 },
  { name: "Ream", code: "REAM", dimension: "COUNT", symbol: "rm", decimalScale: 0, baseUnitCode: "PCS", conversionFactor: 500 },

  // Time
  { name: "Hour", code: "HR", dimension: "TIME", symbol: "hr", decimalScale: 2, isBaseUnit: true },
  { name: "Minute", code: "MIN", dimension: "TIME", symbol: "min", decimalScale: 2, baseUnitCode: "HR", conversionFactor: 60 },
  { name: "Second", code: "SEC", dimension: "TIME", symbol: "sec", decimalScale: 2, baseUnitCode: "MIN", conversionFactor: 60 },
  { name: "Day", code: "DAY", dimension: "TIME", symbol: "day", decimalScale: 2, baseUnitCode: "HR", conversionFactor: 24 },
  { name: "Week", code: "WK", dimension: "TIME", symbol: "wk", decimalScale: 2, baseUnitCode: "DAY", conversionFactor: 7 },
  { name: "Month", code: "MTH", dimension: "TIME", symbol: "mth", decimalScale: 2, baseUnitCode: "DAY", conversionFactor: 30 },

  // Common restaurant/hospitality units
  { name: "Plate", code: "PLATE", dimension: "COUNT", symbol: "plate", decimalScale: 0, baseUnitCode: "PCS", conversionFactor: 1 },
  { name: "Portion", code: "PORTION", dimension: "COUNT", symbol: "portion", decimalScale: 0, baseUnitCode: "PCS", conversionFactor: 1 },
  { name: "Strip", code: "STRIP", dimension: "COUNT", symbol: "strip", decimalScale: 0, baseUnitCode: "PCS", conversionFactor: 1 },
  { name: "Scoop", code: "SCOOP", dimension: "COUNT", symbol: "scoop", decimalScale: 0, baseUnitCode: "PCS", conversionFactor: 1 },
  { name: "Teaspoon", code: "TSP", dimension: "VOLUME", symbol: "tsp", decimalScale: 1, baseUnitCode: "ML", conversionFactor: 5 },
  { name: "Tablespoon", code: "TBSP", dimension: "VOLUME", symbol: "tbsp", decimalScale: 1, baseUnitCode: "TSP", conversionFactor: 3 },
  { name: "Cup", code: "CUP", dimension: "VOLUME", symbol: "cup", decimalScale: 1, baseUnitCode: "ML", conversionFactor: 240 },
  { name: "Pinch", code: "PINCH", dimension: "COUNT", symbol: "pinch", decimalScale: 0, baseUnitCode: "PCS", conversionFactor: 1 },
  { name: "Dash", code: "DASH", dimension: "VOLUME", symbol: "dash", decimalScale: 1, baseUnitCode: "TSP", conversionFactor: 0.125 },

  // Nepal-specific units
  { name: "Mana (मान)", code: "MANA", dimension: "VOLUME", symbol: "मना", decimalScale: 2, baseUnitCode: "LTR", conversionFactor: 0.55 },
  { name: "Pathi (पाथी)", code: "PATHI", dimension: "VOLUME", symbol: "पाथी", decimalScale: 2, baseUnitCode: "MANA", conversionFactor: 8 },
  { name: "Muri (मुरी)", code: "MURI", dimension: "VOLUME", symbol: "मुरी", decimalScale: 2, baseUnitCode: "PATHI", conversionFactor: 20 },
  { name: "Tola (तोला)", code: "TOLA", dimension: "MASS", symbol: "तोला", decimalScale: 2, baseUnitCode: "G", conversionFactor: 11.66 },
  { name: "Chatak (चटाक)", code: "CHATAK", dimension: "MASS", symbol: "चटाक", decimalScale: 2, baseUnitCode: "TOLA", conversionFactor: 5 },
  { name: "Pau (पाउ)", code: "PAU", dimension: "MASS", symbol: "पाउ", decimalScale: 2, baseUnitCode: "KG", conversionFactor: 0.25 },
  { name: "Dharni (धर्नी)", code: "DHARNI", dimension: "MASS", symbol: "धर्नी", decimalScale: 2, baseUnitCode: "KG", conversionFactor: 2.5 },
  { name: "Kaththa (कठ्ठा)", code: "KATHTHA", dimension: "AREA", symbol: "कठ्ठा", decimalScale: 2, baseUnitCode: "SQM", conversionFactor: 338.63 },
  { name: "Bigha (बीघा)", code: "BIGHA", dimension: "AREA", symbol: "बीघा", decimalScale: 2, baseUnitCode: "KATHTHA", conversionFactor: 20 },
  { name: "Ropani (रोपनी)", code: "ROPANI", dimension: "AREA", symbol: "रोपनी", decimalScale: 2, baseUnitCode: "SQM", conversionFactor: 508.72 },
  { name: "Aana (आना)", code: "AANA", dimension: "AREA", symbol: "आना", decimalScale: 2, baseUnitCode: "ROPANI", conversionFactor: 16 },
  { name: "Daam (दाम)", code: "DAAM", dimension: "AREA", symbol: "दाम", decimalScale: 2, baseUnitCode: "AANA", conversionFactor: 4 },
  { name: "Paisa (पैसा)", code: "PAISA_AREA", dimension: "AREA", symbol: "पैसा", decimalScale: 2, baseUnitCode: "DAAM", conversionFactor: 4 },
] as const;

export default function UnitsPage() {
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);
  const [searchTerm, setSearchTerm] = useState("");

  // Modals state
  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [selectedUnitIdForDetails, setSelectedUnitIdForDetails] = useState<string | null>(null);
  const [selectedUnitIdForEdit, setSelectedUnitIdForEdit] = useState<string | null>(null);
  const [unitToDelete, setUnitToDelete] = useState<Unit | null>(null);
  const [isLoadStandardOpen, setIsLoadStandardOpen] = useState(false);
  const [selectedStandardUnits, setSelectedStandardUnits] = useState<Set<string>>(new Set());
  const [isLoadingStandard, setIsLoadingStandard] = useState(false);

  // Query units list
  const { data, isLoading, isFetching, refetch } = useGetUnitsQuery({
    page,
    size: pageSize,
    search: searchTerm.trim() || undefined,
    sort: "name,asc",
  });

  const { data: unitToEdit } = useGetUnitQuery(selectedUnitIdForEdit ?? "", {
    skip: !selectedUnitIdForEdit,
  });

  const [activateUnit] = useActivateUnitMutation();
  const [deactivateUnit] = useDeactivateUnitMutation();
  const [createUnit] = useCreateUnitMutation();

  const handleActivate = async (unit: Unit) => {
    try {
      await activateUnit(unit.id).unwrap();
      toast.success(`Unit "${unit.name}" activated!`);
    } catch (err) {
      toast.error("Failed to activate unit", { description: getApiErrorMessage(err) });
    }
  };

  const handleDeactivate = async (unit: Unit) => {
    try {
      await deactivateUnit(unit.id).unwrap();
      toast.success(`Unit "${unit.name}" deactivated.`);
    } catch (err) {
      toast.error("Failed to deactivate unit", { description: getApiErrorMessage(err) });
    }
  };

  const handleLoadStandardUnits = () => {
    const existingCodes = new Set((data?.content ?? []).map((u) => u.code.toUpperCase()));
    const unitsToCreate = STANDARD_UNITS.filter((u) => !existingCodes.has(u.code.toUpperCase()));
    
    // Pre-select all units that don't exist yet
    setSelectedStandardUnits(new Set(unitsToCreate.map((u) => u.code)));
    setIsLoadStandardOpen(true);
  };

  const handleConfirmLoadStandard = async () => {
    if (selectedStandardUnits.size === 0) {
      toast.info("No units selected to create.");
      return;
    }

    // Units that already exist in this company are skipped client-side before the
    // dialog opens, so they are never sent to the backend. Report them explicitly
    // so the outcome is transparent ("N created, M skipped").
    const skipped = STANDARD_UNITS.length - selectedStandardUnits.size;

    setIsLoadingStandard(true);
    let created = 0;
    let failed = 0;
    const failedUnits: Array<{ code: string; reason: string }> = [];

    // Every unit created during this batch, keyed by upper-case code, so a derived
    // unit can resolve a base unit that was created earlier in the same batch (e.g.
    // MG -> G, MM -> CM). Falls back to units that already existed.
    const createdUnitsByCode = new Map<string, { id: number; code: string }>();

    try {
      // First pass: create base units (those without baseUnitCode or isBaseUnit)
      const baseUnits = STANDARD_UNITS.filter(
        (u) => selectedStandardUnits.has(u.code) && (u.isBaseUnit || !u.baseUnitCode)
      );

      for (const u of baseUnits) {
        try {
          const result = await createUnit({
            name: u.name,
            code: u.code,
            dimension: u.dimension,
            symbol: u.symbol,
            decimalScale: u.decimalScale,
            baseUnitId: undefined,
            conversionFactor: undefined,
          }).unwrap();
          created++;
          createdUnitsByCode.set(u.code.toUpperCase(), { id: result.id, code: result.code });
        } catch (err) {
          failed++;
          failedUnits.push({ code: u.code, reason: getApiErrorMessage(err) });
          console.error(`Failed to create base unit ${u.code}:`, err);
        }
      }

      // Second pass: create derived units (those with baseUnitCode)
      const derivedUnits = STANDARD_UNITS.filter(
        (u) => selectedStandardUnits.has(u.code) && u.baseUnitCode
      );

      for (const u of derivedUnits) {
        try {
          const baseUnitCode = u.baseUnitCode!.toUpperCase();
          const createdBase = createdUnitsByCode.get(baseUnitCode);
          const existingBase = (data?.content ?? []).find((bu) => bu.code.toUpperCase() === baseUnitCode);
          const baseUnit = createdBase ?? existingBase;

          if (!baseUnit) {
            failed++;
            failedUnits.push({
              code: u.code,
              reason: `Base unit ${u.baseUnitCode} not found`,
            });
            continue;
          }
          const result = await createUnit({
            name: u.name,
            code: u.code,
            dimension: u.dimension,
            symbol: u.symbol,
            decimalScale: u.decimalScale,
            baseUnitId: baseUnit.id,
            conversionFactor: u.conversionFactor,
          }).unwrap();
          created++;
          createdUnitsByCode.set(u.code.toUpperCase(), { id: result.id, code: result.code });
        } catch (err) {
          failed++;
          failedUnits.push({ code: u.code, reason: getApiErrorMessage(err) });
          console.error(`Failed to create derived unit ${u.code}:`, err);
        }
      }

      const summary: string[] = [];
      if (created > 0) summary.push(`${created} unit${created !== 1 ? "s" : ""} created`);
      if (skipped > 0) summary.push(`${skipped} already existed`);
      if (summary.length > 0) {
        toast.success(summary.join(", "));
      } else {
        toast.info("No units were created.");
      }

      if (failed > 0) {
        toast.error(
          `${failed} unit${failed !== 1 ? "s" : ""} failed to create.`,
          {
            description: failedUnits.map((f) => `${f.code}: ${f.reason}`).join("\n"),
          }
        );
      }

      setIsLoadStandardOpen(false);
      setSelectedStandardUnits(new Set());
      await refetch();
    } catch (err) {
      toast.error("Failed to load standard units", { description: getApiErrorMessage(err) });
    } finally {
      setIsLoadingStandard(false);
    }
  };

  const toggleAllStandardUnits = () => {
    const existingCodes = new Set((data?.content ?? []).map((u) => u.code.toUpperCase()));
    const allNewCodes = STANDARD_UNITS.filter((u) => !existingCodes.has(u.code.toUpperCase())).map((u) => u.code);
    if (selectedStandardUnits.size === allNewCodes.length) {
      setSelectedStandardUnits(new Set());
    } else {
      setSelectedStandardUnits(new Set(allNewCodes));
    }
  };

  const units = data?.content ?? [];
  const totalElements = data?.totalElements ?? 0;
  const totalPages = data?.totalPages ?? 1;
  const existingCodes = new Set(units.map((u) => u.code.toUpperCase()));
  const newStandardUnits = STANDARD_UNITS.filter((u) => !existingCodes.has(u.code.toUpperCase()));

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      {/* Top Header */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="flex items-center gap-2">
            <h1 className="text-2xl font-bold tracking-tight text-foreground sm:text-3xl">
              Unit Management
            </h1>
            <span className="inline-flex items-center rounded-full bg-primary/10 px-2.5 py-0.5 text-xs font-semibold text-primary">
              {totalElements} Units
            </span>
          </div>
          <p className="mt-1 text-sm text-muted-foreground">
            Manage the units of measure inventory quantities are recorded in.
          </p>
        </div>

        <div className="flex flex-col gap-2 sm:flex-row sm:items-center gap-2">
          <Button
            variant="outline"
            onClick={handleLoadStandardUnits}
            className="gap-2 self-start sm:self-auto shadow-sm"
          >
            <Download className="size-4" />
            Load Standard/Custom Units
          </Button>
          <Button onClick={() => setIsCreateOpen(true)} className="gap-2 self-start sm:self-auto shadow-sm">
            <Plus className="size-4" />
            Add Unit
          </Button>
        </div>
      </div>

      {/* Filter Toolbar */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between rounded-xl border border-border bg-card p-3 shadow-sm">
        <div className="flex flex-1 items-center gap-3">
          <div className="relative flex-1 max-w-sm">
            <Search className="absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
            <Input
              placeholder="Search by name or code..."
              value={searchTerm}
              onChange={(e) => {
                setSearchTerm(e.target.value);
                setPage(0);
              }}
              className="pl-9 h-9"
            />
          </div>
        </div>

        <Button
          variant="outline"
          size="sm"
          onClick={() => refetch()}
          disabled={isFetching}
          className="gap-1.5 h-9 self-end sm:self-auto"
        >
          <RefreshCw className={`size-3.5 ${isFetching ? "animate-spin" : ""}`} />
          Refresh
        </Button>
      </div>

      {/* Main Units Table */}
      <div className="rounded-xl border border-border bg-card shadow-sm overflow-hidden">
        <Table>
          <TableHeader className="bg-muted/40">
            <TableRow>
              <TableHead>Unit</TableHead>
              <TableHead>Code</TableHead>
              <TableHead>Dimension</TableHead>
              <TableHead>Symbol</TableHead>
              <TableHead>Decimal Places</TableHead>
              <TableHead>Status</TableHead>
              <TableHead className="text-right">Actions</TableHead>
            </TableRow>
          </TableHeader>

          <TableBody>
            {isLoading ? (
              Array.from({ length: 5 }).map((_, idx) => (
                <TableRow key={idx}>
                  <TableCell>
                    <div className="flex items-center gap-3">
                      <Skeleton className="size-9 rounded-lg" />
                      <div className="space-y-1">
                        <Skeleton className="h-4 w-32" />
                        <Skeleton className="h-3 w-24" />
                      </div>
                    </div>
                  </TableCell>
                  <TableCell><Skeleton className="h-4 w-16" /></TableCell>
                  <TableCell><Skeleton className="h-4 w-24" /></TableCell>
                  <TableCell><Skeleton className="h-4 w-12" /></TableCell>
                  <TableCell><Skeleton className="h-4 w-16" /></TableCell>
                  <TableCell><Skeleton className="h-5 w-20 rounded-full" /></TableCell>
                  <TableCell className="text-right"><Skeleton className="size-8 rounded-md ml-auto" /></TableCell>
                </TableRow>
              ))
            ) : units.length === 0 ? (
              <TableRow>
                <TableCell colSpan={7} className="h-64 text-center">
                  <div className="flex flex-col items-center justify-center gap-2">
                    <div className="flex size-12 items-center justify-center rounded-full bg-muted">
                      <Ruler className="size-6 text-muted-foreground" />
                    </div>
                    <p className="text-base font-semibold text-foreground">No units found</p>
                    <p className="text-sm text-muted-foreground max-w-sm">
                      {searchTerm
                        ? "No units match your search."
                        : "No units created yet. Click 'Add Unit' to define the first one."}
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
              units.map((unit) => {
                const initials = unit.name?.[0]?.toUpperCase() ?? "U";
                return (
                  <TableRow key={unit.id} className="group transition-colors hover:bg-muted/50">
                    <TableCell>
                      <div className="flex items-center gap-3">
                        <Avatar className="size-9 border border-border">
                          <AvatarFallback className="bg-primary/10 text-xs font-bold text-primary">
                            {initials}
                          </AvatarFallback>
                        </Avatar>
                        <div className="min-w-0">
                          <p className="font-medium text-foreground truncate">{unit.name}</p>
                          <p className="text-xs text-muted-foreground truncate">ID: {unit.id}</p>
                        </div>
                      </div>
                    </TableCell>

                    <TableCell className="text-sm font-mono text-muted-foreground">
                      {unit.code}
                    </TableCell>

                    <TableCell className="text-sm text-foreground">
                      {formatUnitDimension(unit.dimension)}
                    </TableCell>

                    <TableCell className="text-sm text-muted-foreground">
                      {unit.symbol ?? "—"}
                    </TableCell>

                    <TableCell className="text-sm text-muted-foreground">
                      {unit.decimalScale ?? 0}
                    </TableCell>

                    <TableCell>
                      <UnitStatusBadge isActive={unit.isActive} />
                    </TableCell>

                    <TableCell className="text-right">
                      <DropdownMenu modal>
                        <DropdownMenuTrigger asChild>
                          <Button variant="ghost" size="icon" className="size-8">
                            <MoreVertical className="size-4" />
                            <span className="sr-only">Open menu</span>
                          </Button>
                        </DropdownMenuTrigger>
                        <DropdownMenuContent align="end" className="z-[9999] w-48">
                          <DropdownMenuItem onClick={() => setSelectedUnitIdForDetails(unit.id.toString())}>
                            <Eye className="mr-2 size-4 text-muted-foreground" />
                            View Details
                          </DropdownMenuItem>

                          <DropdownMenuItem onClick={() => setSelectedUnitIdForEdit(unit.id.toString())}>
                            <Pencil className="mr-2 size-4 text-muted-foreground" />
                            Edit Unit
                          </DropdownMenuItem>

                          <DropdownMenuSeparator />

                          {!unit.isActive ? (
                            <DropdownMenuItem onClick={() => handleActivate(unit)}>
                              <CheckCircle2 className="mr-2 size-4 text-emerald-600" />
                              Activate Unit
                            </DropdownMenuItem>
                          ) : (
                            <DropdownMenuItem onClick={() => handleDeactivate(unit)}>
                              <PauseCircle className="mr-2 size-4 text-amber-600" />
                              Deactivate Unit
                            </DropdownMenuItem>
                          )}

                          <DropdownMenuSeparator />

                          <DropdownMenuItem
                            className="text-destructive focus:text-destructive"
                            onClick={() => setUnitToDelete(unit)}
                          >
                            <Trash2 className="mr-2 size-4" />
                            Delete Unit
                          </DropdownMenuItem>
                        </DropdownMenuContent>
                      </DropdownMenu>
                    </TableCell>
                  </TableRow>
                );
              })
            )}
          </TableBody>
        </Table>

        {/* Pagination Bar */}
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between border-t border-border px-4 py-3 bg-muted/20 text-sm">
          <div className="text-muted-foreground">
            Showing <span className="font-medium text-foreground">{units.length}</span> of{" "}
            <span className="font-medium text-foreground">{totalElements}</span> total units
          </div>

          <div className="flex items-center gap-4">
            <div className="flex items-center gap-2">
              <span className="text-xs text-muted-foreground">Per page:</span>
              <select
                value={pageSize}
                onChange={(e) => {
                  setPageSize(Number(e.target.value));
                  setPage(0);
                }}
                className="h-8 rounded border border-input bg-background px-2 py-0.5 text-xs shadow-sm"
              >
                <option value="5">5</option>
                <option value="10">10</option>
                <option value="20">20</option>
                <option value="50">50</option>
              </select>
            </div>

            <div className="flex items-center gap-1">
              <span className="text-xs text-muted-foreground mr-2">
                Page {page + 1} of {totalPages || 1}
              </span>
              <Button
                variant="outline"
                size="icon"
                className="size-8"
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                disabled={page === 0 || isLoading}
              >
                <ChevronLeft className="size-4" />
              </Button>
              <Button
                variant="outline"
                size="icon"
                className="size-8"
                onClick={() => setPage((p) => p + 1)}
                disabled={page >= totalPages - 1 || isLoading}
              >
                <ChevronRight className="size-4" />
              </Button>
            </div>
          </div>
        </div>
      </div>

      {/* Dialog Modals */}
      <CreateUnitDialog open={isCreateOpen} onOpenChange={setIsCreateOpen} />

      <EditUnitDialog
        unit={unitToEdit ?? null}
        open={!!selectedUnitIdForEdit}
        onOpenChange={(open) => {
          if (!open) setSelectedUnitIdForEdit(null);
        }}
      />

      <UnitDetailsSheet
        unitId={selectedUnitIdForDetails}
        open={!!selectedUnitIdForDetails}
        onOpenChange={(open) => {
          if (!open) setSelectedUnitIdForDetails(null);
        }}
        onEdit={() => {
          const uid = selectedUnitIdForDetails;
          setSelectedUnitIdForDetails(null);
          setSelectedUnitIdForEdit(uid);
        }}
        onDelete={() => {
          const target = units.find((u) => u.id.toString() === selectedUnitIdForDetails);
          setSelectedUnitIdForDetails(null);
          if (target) setUnitToDelete(target);
        }}
      />

      <DeleteUnitDialog
        unit={unitToDelete}
        open={!!unitToDelete}
        onOpenChange={(open) => {
          if (!open) setUnitToDelete(null);
        }}
      />

      {/* Load Standard/Custom Units Dialog */}
      <Dialog open={isLoadStandardOpen} onOpenChange={setIsLoadStandardOpen}>
        <DialogContent className="max-w-2xl max-h-[80vh]">
          <DialogHeader>
            <div className="flex items-center gap-2">
              <div className="flex size-9 items-center justify-center rounded-lg bg-primary/10 text-primary">
                <Download className="size-5" />
              </div>
              <div>
                <DialogTitle>Load Standard/Custom Units</DialogTitle>
                <DialogDescription>
                  Select standard and Nepal-specific units to create. Existing units are skipped automatically.
                </DialogDescription>
              </div>
            </div>
          </DialogHeader>

          <div className="space-y-4 py-2 max-h-[50vh] overflow-y-auto">
            {/* Select All / None */}
            <div className="flex items-center justify-between py-2 border-b border-border/40">
              <div className="flex items-center gap-2">
                <Checkbox
                  id="select-all-standard"
                  checked={selectedStandardUnits.size === newStandardUnits.length && newStandardUnits.length > 0}
                  onCheckedChange={toggleAllStandardUnits}
                  disabled={newStandardUnits.length === 0}
                />
                <Label htmlFor="select-all-standard" className="text-sm font-medium cursor-pointer">
                  {newStandardUnits.length === 0
                    ? "All standard units already exist"
                    : `Select All (${newStandardUnits.length} new units)`}
                </Label>
              </div>
              <span className="text-xs text-muted-foreground">
                {STANDARD_UNITS.length - newStandardUnits.length} already exist
              </span>
            </div>

            {/* Dimension Groups */}
            <div className="space-y-3">
              {["MASS", "VOLUME", "LENGTH", "AREA", "COUNT", "TIME"].map((dimension) => {
                const dimensionUnits = STANDARD_UNITS.filter(
                  (u) => u.dimension === dimension && !existingCodes.has(u.code.toUpperCase())
                );
                if (dimensionUnits.length === 0) return null;

                const isAllSelected = dimensionUnits.every((u) => selectedStandardUnits.has(u.code));

                return (
                  <div key={dimension} className="space-y-2">
                    <div className="flex items-center gap-2 py-1 px-2 rounded bg-muted/30">
                      <Checkbox
                        id={`dim-${dimension}`}
                        checked={isAllSelected}
                        onCheckedChange={() => {
                          if (isAllSelected) {
                            dimensionUnits.forEach((u) => setSelectedStandardUnits((prev) => {
                              const next = new Set(prev);
                              next.delete(u.code);
                              return next;
                            }));
                          } else {
                            dimensionUnits.forEach((u) => setSelectedStandardUnits((prev) => {
                              const next = new Set(prev);
                              next.add(u.code);
                              return next;
                            }));
                          }
                        }}
                        disabled={dimensionUnits.length === 0}
                      />
                      <Label htmlFor={`dim-${dimension}`} className="text-sm font-medium cursor-pointer">
                        {dimension} ({dimensionUnits.length})
                      </Label>
                    </div>
                    <div className="grid grid-cols-2 sm:grid-cols-3 gap-1.5 pl-6">
                      {dimensionUnits.map((u) => (
                        <label
                          key={u.code}
                          className="flex items-center gap-2 py-1 px-2 rounded hover:bg-muted/50 cursor-pointer text-sm"
                        >
                          <Checkbox
                            id={`unit-${u.code}`}
                            checked={selectedStandardUnits.has(u.code)}
                            onCheckedChange={() => {
                              setSelectedStandardUnits((prev) => {
                                const next = new Set(prev);
                                if (next.has(u.code)) next.delete(u.code);
                                else next.add(u.code);
                                return next;
                              });
                            }}
                          />
                          <div className="flex-1 min-w-0">
                            <span className="font-medium text-foreground truncate block">{u.name}</span>
                            <span className="text-xs text-muted-foreground truncate block">
                              {u.code} • {u.symbol ?? "—"} • {u.dimension === "COUNT" ? "0" : u.decimalScale} dp
                              {u.baseUnitCode && (
                                <> → 1 {u.baseUnitCode} = {u.conversionFactor} {u.code}</>
                              )}
                            </span>
                          </div>
                        </label>
                      ))}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          <DialogFooter className="gap-2">
            <Button
              type="button"
              variant="outline"
              onClick={() => setIsLoadStandardOpen(false)}
              disabled={isLoadingStandard}
            >
              Cancel
            </Button>
            <Button
              type="button"
              onClick={handleConfirmLoadStandard}
              disabled={isLoadingStandard || selectedStandardUnits.size === 0}
            >
              {isLoadingStandard && <Loader2 className="mr-2 size-4 animate-spin" />}
              {isLoadingStandard ? "Creating..." : `Create ${selectedStandardUnits.size} Unit${selectedStandardUnits.size !== 1 ? "s" : ""}`}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}