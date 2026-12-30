"use client";

import * as React from "react";
import {
  Search,
  ShoppingCart,
  Plus,
  Minus,
  Trash2,
  Users,
  User,
  ArrowRightLeft,
  Merge,
  Sparkles,
  Receipt,
  UtensilsCrossed,
  RefreshCw,
  Edit,
  Loader2,
  UserPlus,
  Printer,
  SlidersHorizontal,
  Flame,
  Wine,
  ChefHat,
  Cake,
  Banknote,
  CreditCard,
  Wallet,
  Building2,
  Split,
  CheckCircle2,
  Bike,
  ShoppingBag,
  LayoutGrid,
  Store,
  DoorOpen,
  Maximize2,
  Minimize2,
  ArrowLeft,
  ChevronLeft,
  ChevronRight,
  ChevronDown,
  ChevronUp,
  MoreVertical,
  Volume2,
  VolumeX,
  AlertTriangle,
  ExternalLink,
  X,
} from "lucide-react";
import Link from "next/link";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Checkbox } from "@/components/ui/checkbox";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogFooter,
  DialogDescription,
} from "@/components/ui/dialog";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import {
  posRestaurantService,
  type PosTable,
  type KitchenOrder,
  type KitchenOrderLine,
  type TableBillSummaryResponse,
  type KitchenTicketResponse,
  type RestaurantModifierPreset,
} from "@/services/pos-restaurant.service";
import { useGetPosQuickItemGridQuery } from "@/services/pos-quick-item.service";
import { useLazyScanPosItemQuery } from "@/services/pos-scan.service";
import { usePosCapabilities } from "@/config/pos-capabilities";
import { useSelectedCompany } from "@/config/company-context";
import { useAppSelector } from "@/store/hooks";
import { axiosInstance } from "@/services/http-client";
import {
  useGetMyOpenPosSessionsQuery,
  useGetOpenPosSessionForRegisterQuery,
  useOpenPosSessionMutation,
  useClosePosSessionMutation,
  type PosSession,
} from "@/services/pos-session.service";
import { SessionCloseModal } from "@/components/pos/session-close-modal";
import { PaymentCheckoutModal } from "@/components/payments/payment-checkout-modal";
import {
  useGetEnabledProvidersForBranchQuery,
  type PaymentProviderType,
  type PaymentStatus,
} from "@/services/payment-config.service";
import { useGetPosRegistersQuery } from "@/services/pos-register.service";
import {
  useCheckoutMutation,
  type PosPaymentMethod,
  type CheckoutRequest,
} from "@/services/pos-transaction.service";
import {
  useGetActiveCustomersQuery,
  useGetCustomerStatementQuery,
  useCreateCustomerMutation,
  type Customer,
  type CreateCustomerRequest,
} from "@/services/customer.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { useGetSellableItemsQuery } from "@/services/item.service";
import { useGetCompanyQuery } from "@/services/company.service";
import { PrintPortal, usePrintDocument } from "@/components/print/print-portal";
import { toast } from "sonner";
import { cn } from "@/lib/utils";

type OrderLine = {
  itemId: number;
  name: string;
  price: number;
  qty: number;
  isExistingKot?: boolean;
  station?: string;
  modifiers?: string;
  modifierPrice?: number;
  course?: number;
  taxabilityType?: string | null;
  vatRate?: number | null;
};

type TableCartState = {
  orderLines: OrderLine[];
  waiter?: string;
  orderNotes?: string;
  customerPhone?: string;
  deliveryPartner?: string;
  deliveryAddress?: string;
  deliveryCharge?: number;
  tokenNumber?: string;
};

type CompletedReceiptState = {
  isTaxInvoice?: boolean;
  transactionNumber?: string | null;
  transactionDateNp?: string | null;
  tableNumber?: string | null;
  section?: string | null;
  waiter?: string | null;
  customerName?: string | null;
  customerPanNumber?: string | null;
  subtotalAmount?: number | null;
  discountAmount?: number | null;
  discountReason?: string | null;
  serviceChargeAmount?: number | null;
  vatAmount?: number | null;
  totalAmount?: number | null;
  paymentMethod?: string | null;
  amountTendered?: number | null;
  changeAmount?: number | null;
  paymentReference?: string | null;
  roomNumber?: string | null;
  guestName?: string | null;
  splitPaymentDetails?: string | null;
  splitCashAmount?: number | null;
  splitDigitalAmount?: number | null;
  splitCreditRemainder?: number | null;
  orderType?: string | null;
  tokenNumber?: string | null;
  deliveryPartner?: string | null;
  deliveryAddress?: string | null;
  customerPhone?: string | null;
  deliveryCharge?: number | null;
  orderedLinesSnapshot?: OrderLine[];
  printCount?: number | null;
};

const statusColor = (status: PosTable["status"]) => {
  switch (status) {
    case "FREE":
      return "bg-emerald-500/20 text-emerald-300 border-emerald-500/40";
    case "OCCUPIED":
      return "bg-amber-500/20 text-amber-300 border-amber-500/40";
    case "ORDERED":
      return "bg-violet-500/20 text-violet-300 border-violet-500/40";
    case "RESERVED":
      return "bg-blue-500/20 text-blue-300 border-blue-500/40";
    case "BILLING":
      return "bg-red-500/20 text-red-300 border-red-500/40";
    case "CLEANING":
      return "bg-slate-500/20 text-slate-300 border-slate-500/40";
    default:
      return "bg-slate-500/20 text-slate-300 border-slate-500/40";
  }
};

const statusLabel = (status: PosTable["status"]) => {
  switch (status) {
    case "FREE":
      return "Available";
    case "OCCUPIED":
      return "Occupied";
    case "ORDERED":
      return "Ordered";
    case "RESERVED":
      return "Reserved";
    case "BILLING":
      return "Billing";
    case "CLEANING":
      return "Cleaning";
    default:
      return status;
  }
};

function resolveDefaultCourse(categoryName?: string | null, itemName?: string | null): number {
  const cat = (categoryName || "").toLowerCase();
  const name = (itemName || "").toLowerCase();
  const text = `${cat} ${name}`;

  // Course 3: Desserts / Sweets / Bakery / Ice Cream / Cold Treats
  if (
    text.includes("dessert") ||
    text.includes("sweet") ||
    text.includes("ice cream") ||
    text.includes("bakery") ||
    text.includes("cake") ||
    text.includes("pastry") ||
    text.includes("mithai") ||
    text.includes("halwa") ||
    text.includes("gulab") ||
    text.includes("rasgulla") ||
    text.includes("rasbari") ||
    text.includes("jalebi") ||
    text.includes("kheer") ||
    text.includes("laddu") ||
    text.includes("barfi") ||
    text.includes("peda")
  ) {
    return 3;
  }

  // Course 1: Starters / Snacks / Appetizers / Soups / Salads / Chaat
  if (
    text.includes("starter") ||
    text.includes("snack") ||
    text.includes("appetizer") ||
    text.includes("soup") ||
    text.includes("salad") ||
    text.includes("chaat") ||
    text.includes("samosa") ||
    text.includes("pakoda") ||
    text.includes("kachori") ||
    text.includes("fry") ||
    text.includes("tikka") ||
    text.includes("kebab") ||
    text.includes("momo") ||
    text.includes("rolls") ||
    text.includes("chhoila") ||
    text.includes("sekuwa")
  ) {
    return 1;
  }

  // Course 2: Mains (Curries, Rice, Thali, Bread, Naan, Noodles, Pizza, Burger, Pasta)
  return 2;
}

export default function RestaurantPosTerminalPage() {
  const capabilities = usePosCapabilities();
  const selectedCompany = useSelectedCompany();
  const { data: companyDetails } = useGetCompanyQuery(selectedCompany?.id ?? 0, {
    skip: !selectedCompany?.id,
  });
  const isCompanyVatRegistered = Boolean(
    selectedCompany?.vatRegistered ?? companyDetails?.vatRegistered,
  );
  const tenantId = useAppSelector((s) => s.auth.tenantId);
  const [settings, setSettings] = React.useState<Record<string, boolean>>({
    dineIn: true,
    takeaway: true,
    delivery: false,
    tableManagement: true,
    kot: true,
    kds: true,
    kitchenPrinter: false,
    waiterAssignment: true,
    orderNotes: true,
  });
  const [activeTab, setActiveTab] = React.useState<"floor" | "menu" | "kds">("floor");
  const [mobileSection, setMobileSection] = React.useState<"tables" | "menu" | "cart">("menu");
  const [mobileMetaExpanded, setMobileMetaExpanded] = React.useState(false);
  const [tables, setTables] = React.useState<PosTable[]>([]);
  const [loadingTables, setLoadingTables] = React.useState(false);
  const [selectedTable, setSelectedTable] = React.useState<PosTable | null>(null);
  const [kitchenOrders, setKitchenOrders] = React.useState<KitchenOrder[]>([]);
  const [currentBill, setCurrentBill] = React.useState<TableBillSummaryResponse | null>(null);
  const [loadingBill, setLoadingBill] = React.useState(false);

  // KDS & Station Routing State
  const [kdsOrders, setKdsOrders] = React.useState<KitchenOrder[]>([]);
  const [kdsLines, setKdsLines] = React.useState<Record<number, KitchenOrderLine[]>>({});
  const [kdsFilter, setKdsFilter] = React.useState<"ALL" | "PENDING" | "PREPARING" | "READY">(
    "ALL",
  );
  const [kdsStationFilter, setKdsStationFilter] = React.useState<string>("ALL");
  const [kdsSoundEnabled, setKdsSoundEnabled] = React.useState<boolean>(true);
  const knownKdsOrderIdsRef = React.useRef<Set<number>>(new Set());
  const isKdsInitializedRef = React.useRef<boolean>(false);

  const playKitchenChime = React.useCallback(() => {
    if (typeof window === "undefined") return;
    try {
      const AudioCtx =
        window.AudioContext ||
        (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      if (!AudioCtx) return;
      const ctx = new AudioCtx();
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = "sine";
      osc.frequency.setValueAtTime(880, ctx.currentTime);
      osc.frequency.exponentialRampToValueAtTime(1760, ctx.currentTime + 0.15);
      gain.gain.setValueAtTime(0.3, ctx.currentTime);
      gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.4);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start();
      osc.stop(ctx.currentTime + 0.4);
    } catch {
      // Ignore audio policy restriction if user has not interacted yet
    }
  }, []);

  const [search, setSearch] = React.useState("");
  const [orderLines, setOrderLines] = React.useState<OrderLine[]>([]);
  const [orderMode, setOrderMode] = React.useState<"dine-in" | "takeaway" | "delivery">("dine-in");
  const [tokenNumber, setTokenNumber] = React.useState<string>("");
  const [customerPhone, setCustomerPhone] = React.useState<string>("");
  const [deliveryPartner, setDeliveryPartner] = React.useState<string>("Pathao Food");
  const [deliveryAddress, setDeliveryAddress] = React.useState<string>("");
  const [deliveryCharge, setDeliveryCharge] = React.useState<number>(0);
  const [isOnline, setIsOnline] = React.useState<boolean>(true);
  const [isFullscreen, setIsFullscreen] = React.useState(false);
  const [isTablesCollapsed, setIsTablesCollapsed] = React.useState(false);

  // Restore fullscreen / kiosk preference
  React.useEffect(() => {
    if (typeof window !== "undefined") {
      const saved = localStorage.getItem("pos_restaurant_fullscreen");
      if (saved === "true") {
        setIsFullscreen(true);
      }
    }
  }, []);

  const toggleFullscreen = React.useCallback(async () => {
    setIsFullscreen((prev) => {
      const next = !prev;
      if (typeof window !== "undefined") {
        localStorage.setItem("pos_restaurant_fullscreen", String(next));
        window.dispatchEvent(
          new CustomEvent("pos:fullscreen-change", { detail: { isFullscreen: next } }),
        );
        if (next) {
          if (!document.fullscreenElement && document.documentElement.requestFullscreen) {
            document.documentElement.requestFullscreen().catch(() => {});
          }
        } else {
          if (document.fullscreenElement && document.exitFullscreen) {
            document.exitFullscreen().catch(() => {});
          }
        }
      }
      return next;
    });
  }, []);

  // Listen for native fullscreen change (e.g. user pressed Esc)
  React.useEffect(() => {
    const handleFullscreenChange = () => {
      const isNative = Boolean(document.fullscreenElement);
      if (!isNative && isFullscreen) {
        setIsFullscreen(false);
        if (typeof window !== "undefined") {
          localStorage.setItem("pos_restaurant_fullscreen", "false");
          window.dispatchEvent(
            new CustomEvent("pos:fullscreen-change", { detail: { isFullscreen: false } }),
          );
        }
      }
    };
    document.addEventListener("fullscreenchange", handleFullscreenChange);
    return () => document.removeEventListener("fullscreenchange", handleFullscreenChange);
  }, [isFullscreen]);

  // Back Office return helper
  const handleBackOffice = React.useCallback(() => {
    if (isFullscreen) {
      setIsFullscreen(false);
      if (typeof window !== "undefined") {
        localStorage.setItem("pos_restaurant_fullscreen", "false");
        window.dispatchEvent(
          new CustomEvent("pos:fullscreen-change", { detail: { isFullscreen: false } }),
        );
        if (document.fullscreenElement && document.exitFullscreen) {
          document.exitFullscreen().catch(() => {});
        }
      }
    }
  }, [isFullscreen]);

  // Hotkey listener (F11 or Alt+F toggles full-screen kiosk mode, Alt+T toggles floor tables panel)
  React.useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === "F11" || (e.altKey && (e.key === "f" || e.key === "F"))) {
        e.preventDefault();
        void toggleFullscreen();
      } else if (e.altKey && (e.key === "t" || e.key === "T")) {
        e.preventDefault();
        setIsTablesCollapsed((prev) => !prev);
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [toggleFullscreen]);

  const [sendingKot, setSendingKot] = React.useState(false);
  const [guestCount, setGuestCount] = React.useState<number>(2);
  const [waiter, setWaiter] = React.useState<string>("");
  const [orderNotes, setOrderNotes] = React.useState<string>("");

  // Per-Table & Per-Mode Cart Isolation State
  const [tableCarts, setTableCarts] = React.useState<Record<string, TableCartState>>({});
  const tableCartsRef = React.useRef<Record<string, TableCartState>>({});
  tableCartsRef.current = tableCarts;

  const selectedTableRef = React.useRef<PosTable | null>(selectedTable);
  selectedTableRef.current = selectedTable;

  const orderModeRef = React.useRef(orderMode);
  orderModeRef.current = orderMode;

  const orderLinesRef = React.useRef<OrderLine[]>(orderLines);
  orderLinesRef.current = orderLines;

  const waiterRef = React.useRef(waiter);
  waiterRef.current = waiter;

  const orderNotesRef = React.useRef(orderNotes);
  orderNotesRef.current = orderNotes;

  const tokenNumberRef = React.useRef(tokenNumber);
  tokenNumberRef.current = tokenNumber;

  const customerPhoneRef = React.useRef(customerPhone);
  customerPhoneRef.current = customerPhone;

  const deliveryPartnerRef = React.useRef(deliveryPartner);
  deliveryPartnerRef.current = deliveryPartner;

  const deliveryAddressRef = React.useRef(deliveryAddress);
  deliveryAddressRef.current = deliveryAddress;

  const deliveryChargeRef = React.useRef(deliveryCharge);
  deliveryChargeRef.current = deliveryCharge;

  const getCartKey = React.useCallback(
    (table: PosTable | null, mode: "dine-in" | "takeaway" | "delivery") => {
      if (mode === "dine-in" && table) {
        return `table_${table.id}`;
      }
      return `mode_${mode}`;
    },
    [],
  );

  const handleClearCurrentCart = React.useCallback(() => {
    const key = getCartKey(selectedTableRef.current, orderModeRef.current);
    setOrderLines([]);
    setCurrentBill(null);
    setOrderNotes("");
    setWaiter("");
    setTableCarts((prev) => {
      const updated = { ...prev };
      delete updated[key];
      tableCartsRef.current = updated;
      if (selectedCompany?.id) {
        try {
          localStorage.setItem(
            `pos_restaurant_table_carts_${selectedCompany.id}`,
            JSON.stringify(updated),
          );
        } catch {}
      }
      return updated;
    });
    setTokenNumber("");
    setCustomerPhone("");
    setDeliveryAddress("");
    setDeliveryCharge(0);
    toast.info("Cart cleared");
  }, [getCartKey, selectedCompany?.id]);

  const handleSwitchOrderMode = React.useCallback(
    (newMode: "dine-in" | "takeaway" | "delivery") => {
      if (newMode === orderMode && (newMode !== "dine-in" || selectedTable)) return;

      // 1. Save current cart before switching
      const prevKey = getCartKey(selectedTableRef.current, orderModeRef.current);
      const prevLines = orderLinesRef.current;
      const prevWaiter = waiterRef.current;
      const prevNotes = orderNotesRef.current;

      const latestCarts = { ...tableCartsRef.current };
      if (prevLines.length > 0 || prevWaiter || prevNotes) {
        latestCarts[prevKey] = {
          orderLines: prevLines,
          waiter: prevWaiter,
          orderNotes: prevNotes,
          customerPhone: customerPhoneRef.current,
          deliveryPartner: deliveryPartnerRef.current,
          deliveryAddress: deliveryAddressRef.current,
          deliveryCharge: deliveryChargeRef.current,
          tokenNumber: tokenNumberRef.current,
        };
      } else {
        delete latestCarts[prevKey];
      }
      setTableCarts(latestCarts);
      tableCartsRef.current = latestCarts;
      if (selectedCompany?.id) {
        try {
          localStorage.setItem(
            `pos_restaurant_table_carts_${selectedCompany.id}`,
            JSON.stringify(latestCarts),
          );
        } catch {}
      }

      // 2. Set new mode
      setOrderMode(newMode);
      if (newMode !== "dine-in") {
        setSelectedTable(null);
        setCurrentBill(null);
      }

      // 3. Restore target mode cart
      const nextKey =
        newMode === "dine-in" && selectedTableRef.current
          ? `table_${selectedTableRef.current.id}`
          : `mode_${newMode}`;
      const targetDraft = latestCarts[nextKey];
      setOrderLines(targetDraft?.orderLines ?? []);
      setWaiter(targetDraft?.waiter ?? "");
      setOrderNotes(targetDraft?.orderNotes ?? "");
      setTokenNumber(targetDraft?.tokenNumber ?? "");
      setCustomerPhone(targetDraft?.customerPhone ?? "");
      setDeliveryAddress(targetDraft?.deliveryAddress ?? "");
      setDeliveryCharge(targetDraft?.deliveryCharge ?? 0);
      if (targetDraft?.deliveryPartner) {
        setDeliveryPartner(targetDraft.deliveryPartner);
      }
    },
    [getCartKey, orderMode, selectedCompany?.id, selectedTable],
  );
  const [isPaymentOpen, setIsPaymentOpen] = React.useState(false);
  const [idempotencyKey, setIdempotencyKey] = React.useState<string | null>(null);
  const [checkingOut, setCheckingOut] = React.useState(false);
  const { data: openSessions, refetch: refetchSessions } = useGetMyOpenPosSessionsQuery();
  const [adoptedSession, setAdoptedSession] = React.useState<PosSession | null>(null);
  const session = adoptedSession ?? openSessions?.[0] ?? null;
  const [isSessionModalOpen, setIsSessionModalOpen] = React.useState(false);
  const [isCloseSessionOpen, setIsCloseSessionOpen] = React.useState(false);
  const [sessionRegisterId, setSessionRegisterId] = React.useState<string>("");
  const [openingCashAmount, setOpeningCashAmount] = React.useState<string>("0");
  const branchStateId = useAppSelector((state) => state.branch.activeBranchId);
  const authRoles = useAppSelector((state) => state.auth.user?.roles ?? []);
  const authPermissions = useAppSelector((state) => state.auth.user?.permissions ?? []);
  const canManageExistingSessions = React.useMemo(() => {
    const hasManagerRole = authRoles.some((r) => {
      const normalized = r.replace(/^ROLE_/, "").toUpperCase();
      return (
        normalized === "SUPER_ADMIN" ||
        normalized === "TENANT_ADMIN" ||
        normalized === "OWNER" ||
        normalized === "ADMIN" ||
        normalized === "BRANCH_MANAGER"
      );
    });
    const hasManagePerm = authPermissions.some((p) => {
      const normalized = p.toUpperCase();
      return normalized === "POS_SESSION_MANAGE" || normalized === "POS:SESSION:MANAGE";
    });
    return hasManagerRole || hasManagePerm;
  }, [authRoles, authPermissions]);

  const { data: registersData, refetch: refetchRegisters } = useGetPosRegistersQuery({
    status: "ACTIVE",
    size: 50,
  });
  const selectedShiftRegister = React.useMemo(
    () => registersData?.content.find((r) => String(r.id) === sessionRegisterId) ?? null,
    [registersData, sessionRegisterId]
  );
  const {
    data: openSessionForRegister,
    isFetching: isCheckingRegisterSession,
    refetch: refetchOpenSessionForRegister,
  } = useGetOpenPosSessionForRegisterQuery(Number(sessionRegisterId), {
    skip: !isSessionModalOpen || !sessionRegisterId,
  });

  const conflictSessionId =
    openSessionForRegister?.status === "OPEN"
      ? openSessionForRegister.id
      : selectedShiftRegister?.activeSessionId ??
        selectedShiftRegister?.currentSessionId ??
        null;
  const conflictSessionNumber =
    openSessionForRegister?.status === "OPEN"
      ? openSessionForRegister.sessionNumber
      : selectedShiftRegister?.activeSessionNumber ?? null;
  const conflictOpenedByName =
    openSessionForRegister?.status === "OPEN"
      ? openSessionForRegister.cashierName
      : selectedShiftRegister?.openedByName ?? null;
  const hasRegisterSessionConflict = Boolean(selectedShiftRegister && conflictSessionId !== null);

  React.useEffect(() => {
    setAdoptedSession(null);
    setSessionRegisterId("");
    void refetchSessions();
    void refetchRegisters();
  }, [branchStateId, refetchSessions, refetchRegisters]);

  React.useEffect(() => {
    if (isSessionModalOpen) {
      void refetchRegisters();
      if (sessionRegisterId) {
        void refetchOpenSessionForRegister();
      }
    }
  }, [isSessionModalOpen, sessionRegisterId, refetchRegisters, refetchOpenSessionForRegister]);

  const activeBranchId = React.useMemo(() => {
    const reg = registersData?.content.find((r) => r.id === session?.registerId);
    return session?.branchId ?? reg?.branchId ?? branchStateId ?? null;
  }, [registersData, session, branchStateId]);

  const [openPosSession, { isLoading: isOpeningSession }] = useOpenPosSessionMutation();
  const [closePosSession, { isLoading: isClosingExistingSession }] = useClosePosSessionMutation();

  const handleCloseExistingAndOpenNew = async () => {
    if (!selectedShiftRegister || !conflictSessionId) return;
    try {
      const expectedCash = openSessionForRegister
        ? Number(openSessionForRegister.openingCashAmount ?? 0) +
          Number(openSessionForRegister.totalCashSales ?? 0)
        : 0;
      await closePosSession({
        id: conflictSessionId,
        body: {
          closingCashAmount: expectedCash,
          closeNotes: "Closed by manager before opening new shift",
        },
      }).unwrap();
      const created = await openPosSession({
        registerId: selectedShiftRegister.id,
        openingCashAmount: Number(openingCashAmount) || 0,
      }).unwrap();
      setAdoptedSession(created);
      toast.success(
        `Closed previous shift and opened Session #${created.id} on ${selectedShiftRegister.registerCode}.`
      );
      setIsSessionModalOpen(false);
      void refetchSessions();
      void refetchRegisters();
    } catch (err: unknown) {
      toast.error(getApiErrorMessage(err, "Failed to close existing session and open a new shift"));
    }
  };

  const handleUseExistingSession = () => {
    if (!selectedShiftRegister || !conflictSessionId) return;
    if (!openSessionForRegister) {
      void refetchOpenSessionForRegister();
      toast.info("Loading open session details, please click again.");
      return;
    }
    setAdoptedSession(openSessionForRegister);
    toast.success(
      `Using existing Session #${openSessionForRegister.id} on ${selectedShiftRegister.registerCode}.`
    );
    setIsSessionModalOpen(false);
  };

  const handleOpenSessionSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!sessionRegisterId) {
      toast.error("Please select a POS register");
      return;
    }
    if (hasRegisterSessionConflict) {
      return;
    }
    try {
      const opened = await openPosSession({
        registerId: Number(sessionRegisterId),
        openingCashAmount: Number(openingCashAmount) || 0,
      }).unwrap();
      setAdoptedSession(opened);
      toast.success("POS Register session opened! Billing is now enabled.");
      setIsSessionModalOpen(false);
    } catch (err: unknown) {
      toast.error(getApiErrorMessage(err, "Failed to open session"));
    }
  };
  const [checkout] = useCheckoutMutation();
  const [floor, setFloor] = React.useState<string>("all");

  // Table Management Dialogs State
  const [isTableModalOpen, setIsTableModalOpen] = React.useState(false);
  const [editingTableId, setEditingTableId] = React.useState<number | null>(null);
  const [tableForm, setTableForm] = React.useState({
    tableNumber: "",
    capacity: 4,
    section: "Main Floor",
  });
  const [savingTable, setSavingTable] = React.useState(false);

  // Table Transfer & Merge State
  const [isTransferOpen, setIsTransferOpen] = React.useState(false);
  const [targetTransferTableId, setTargetTransferTableId] = React.useState<string>("");
  const [transferring, setTransferring] = React.useState(false);

  const [isMergeOpen, setIsMergeOpen] = React.useState(false);
  const [targetMergeTableId, setTargetMergeTableId] = React.useState<string>("");
  const [merging, setMerging] = React.useState(false);

  // Modifiers & Add-ons Dialog State
  const [modifierPresets, setModifierPresets] = React.useState<RestaurantModifierPreset[]>([]);
  const [isModifierDialogOpen, setIsModifierDialogOpen] = React.useState(false);
  const [customizingLineIndex, setCustomizingLineIndex] = React.useState<number | null>(null);
  const [selectedModifierTags, setSelectedModifierTags] = React.useState<string[]>([]);
  const [customInstruction, setCustomInstruction] = React.useState<string>("");

  // KOT Ticket Print Dialog State
  const [isTicketDialogOpen, setIsTicketDialogOpen] = React.useState(false);
  const [currentTicket, setCurrentTicket] = React.useState<KitchenTicketResponse | null>(null);
  const [loadingTicket, setLoadingTicket] = React.useState(false);

  // Customers Query for Hospitality Billing
  const { data: customerList } = useGetActiveCustomersQuery();
  const [createCustomer, { isLoading: isCreatingCustomer }] = useCreateCustomerMutation();

  // Hospitality Settlement & Bill State
  const [discountType, setDiscountType] = React.useState<"NONE" | "5%" | "10%" | "15%" | "CUSTOM">(
    "NONE",
  );
  const [customDiscountValue, setCustomDiscountValue] = React.useState<string>("");
  const [discountReason, setDiscountReason] = React.useState<string>("");
  const [applyServiceCharge, setApplyServiceCharge] = React.useState<boolean>(true);
  const [applyVat, setApplyVat] = React.useState<boolean>(false);

  const [posConfig, setPosConfig] = React.useState<{
    id?: number | null;
    serviceChargePercent?: number;
    enabledPaymentMethods?: string | null;
    cashRounding?: boolean;
    tipHandling?: string;
  } | null>(null);

  React.useEffect(() => {
    setApplyVat(isCompanyVatRegistered);
  }, [isCompanyVatRegistered]);
  const [selectedPaymentMethod, setSelectedPaymentMethod] =
    React.useState<PosPaymentMethod>("CASH");

  const availablePaymentMethods = React.useMemo(() => {
    const rawList = [
      { id: "CASH" as const, label: "Cash", icon: Banknote },
      { id: "DIGITAL_WALLET" as const, label: "Fonepay / QR", icon: Wallet },
      { id: "CARD" as const, label: "Card", icon: CreditCard },
      { id: "ROOM_CHARGE" as const, label: "Room Charge", icon: Building2 },
      { id: "CREDIT" as const, label: "Credit / Due", icon: User },
      { id: "SPLIT" as const, label: "Split", icon: Split },
    ];
    if (!posConfig?.enabledPaymentMethods) {
      return rawList;
    }
    const enabled = posConfig.enabledPaymentMethods.split(",").map((s) => s.trim().toUpperCase());
    const filtered = rawList.filter(
      (m) =>
        enabled.includes(m.id) ||
        (m.id === "CREDIT" && posConfig.id == null) ||
        (enabled.includes("OTHER") && (m.id === "ROOM_CHARGE" || m.id === "SPLIT")),
    );
    return filtered.length > 0 ? filtered : rawList;
  }, [posConfig?.enabledPaymentMethods, posConfig?.id]);

  React.useEffect(() => {
    const firstMethod = availablePaymentMethods[0];
    if (firstMethod && !availablePaymentMethods.some((m) => m.id === selectedPaymentMethod)) {
      setSelectedPaymentMethod(firstMethod.id);
    }
  }, [availablePaymentMethods, selectedPaymentMethod]);
  const [amountTenderedInput, setAmountTenderedInput] = React.useState<string>("");
  const [settlementRef, setSettlementRef] = React.useState<string>("");
  const [isGatewayModalOpen, setIsGatewayModalOpen] = React.useState(false);
  const [verifiedGatewayPayment, setVerifiedGatewayPayment] = React.useState<{
    status: PaymentStatus;
    provider: PaymentProviderType;
    internalRef: string;
    providerRef: string | null;
    amount: number;
  } | null>(null);
  const lastGatewayRefString = React.useRef<string | null>(null);
  const [roomNumber, setRoomNumber] = React.useState<string>("");
  const [guestName, setGuestName] = React.useState<string>("");
  const [splitCash, setSplitCash] = React.useState<string>("");
  const [splitQr, setSplitQr] = React.useState<string>("");
  const [splitCard, setSplitCard] = React.useState<string>("");
  const [settlementCustomerId, setSettlementCustomerId] = React.useState<string>("walk-in");
  const [customerPan, setCustomerPan] = React.useState<string>("");
  const [quickAddOpen, setQuickAddOpen] = React.useState(false);
  const [quickAddName, setQuickAddName] = React.useState("");
  const [quickAddPhone, setQuickAddPhone] = React.useState("");
  const [quickAddPan, setQuickAddPan] = React.useState("");
  const [quickAddCreditLimit, setQuickAddCreditLimit] = React.useState("");
  const [quickAddError, setQuickAddError] = React.useState<string | null>(null);
  const [quickAddedCustomer, setQuickAddedCustomer] = React.useState<Customer | null>(null);
  const visibleCustomers = React.useMemo(() => {
    const list = [...(customerList ?? [])];
    if (quickAddedCustomer && !list.some((customer) => customer.id === quickAddedCustomer.id)) {
      list.push(quickAddedCustomer);
    }
    return list;
  }, [customerList, quickAddedCustomer]);
  const selectedCustomer = React.useMemo(
    () => visibleCustomers.find((customer) => String(customer.id) === settlementCustomerId),
    [visibleCustomers, settlementCustomerId],
  );
  const { data: selectedCustomerStatement, isLoading: isCustomerStatementLoading } = useGetCustomerStatementQuery(
    { id: selectedCustomer?.id ?? 0 },
    { skip: !selectedCustomer || selectedPaymentMethod !== "CREDIT" && selectedPaymentMethod !== "SPLIT" },
  );

  // Customer Receipt Print State
  const [completedTx, setCompletedTx] = React.useState<CompletedReceiptState | null>(null);
  const [isReceiptDialogOpen, setIsReceiptDialogOpen] = React.useState<boolean>(false);
  const { triggerPrint, isPrinting } = usePrintDocument();

  const { data: quickItems } = useGetPosQuickItemGridQuery(session?.registerId ?? 0);
  const { data: catalogData } = useGetSellableItemsQuery({ size: 200 });
  const [selectedCategory, setSelectedCategory] = React.useState<string>("ALL");
  const [scanItem] = useLazyScanPosItemQuery();

  const loadTables = React.useCallback(async () => {
    setLoadingTables(true);
    try {
      const res = await posRestaurantService.listTables(activeBranchId);
      setTables(res.data ?? []);
    } catch {
      toast.error("Failed to load tables");
    } finally {
      setLoadingTables(false);
    }
  }, [activeBranchId]);

  const loadKitchenOrders = React.useCallback(async (tableId: number) => {
    try {
      const res = await posRestaurantService.listKitchenOrders(tableId);
      setKitchenOrders(res.data ?? []);
    } catch {
      toast.error("Failed to load kitchen orders");
    }
  }, []);

  const loadCurrentBill = React.useCallback(
    async (tableId: number, cachedDraft?: TableCartState) => {
      setLoadingBill(true);
      try {
        const res = await posRestaurantService.getTableCurrentBill(tableId);
        const bill = res.data ?? null;
        setCurrentBill(bill);

        const kotLines: OrderLine[] =
          bill && bill.lines.length > 0
            ? bill.lines.map((l) => {
                const catItem = catalogData?.content?.find((it) => it.id === l.itemId);
                return {
                  itemId: l.itemId,
                  name: l.itemName,
                  price: l.unitPrice - (l.modifierPrice || 0),
                  qty: l.quantity,
                  isExistingKot: true,
                  station: l.station || undefined,
                  modifiers: l.modifiers || undefined,
                  modifierPrice: l.modifierPrice || 0,
                  taxabilityType: isCompanyVatRegistered
                    ? l.taxabilityType || catItem?.taxabilityType || "TAXABLE"
                    : "EXEMPT",
                  vatRate:
                    isCompanyVatRegistered &&
                    (l.taxabilityType || catItem?.taxabilityType || "TAXABLE") === "TAXABLE"
                      ? (catItem?.vatRate ?? 13)
                      : 0,
                };
              })
            : [];

        // Check draft lines for this table (items added to cart that haven't been fired to KOT yet)
        const draft = cachedDraft ?? tableCartsRef.current[`table_${tableId}`];
        const draftLines = (draft?.orderLines ?? []).filter((l) => !l.isExistingKot);

        // Combined KOT lines and uncommitted draft lines
        const mergedLines = [...kotLines, ...draftLines];
        setOrderLines(mergedLines);

        if (draft?.waiter) {
          setWaiter(draft.waiter);
        } else if (bill?.waiter) {
          setWaiter(bill.waiter);
        }

        if (draft?.orderNotes) {
          setOrderNotes(draft.orderNotes);
        }
      } catch {
        // Fallback to draft lines if backend request fails
        const draft = cachedDraft ?? tableCartsRef.current[`table_${tableId}`];
        if (draft?.orderLines && draft.orderLines.length > 0) {
          setOrderLines(draft.orderLines);
          if (draft.waiter) setWaiter(draft.waiter);
          if (draft.orderNotes) setOrderNotes(draft.orderNotes);
        } else {
          setCurrentBill(null);
          setOrderLines([]);
        }
      } finally {
        setLoadingBill(false);
      }
    },
    [catalogData?.content, isCompanyVatRegistered],
  );

  const handleSelectTable = React.useCallback(
    async (table: PosTable) => {
      // 1. Synchronously persist current cart before switching
      const prevKey = getCartKey(selectedTableRef.current, orderModeRef.current);
      const prevLines = orderLinesRef.current;
      const prevWaiter = waiterRef.current;
      const prevNotes = orderNotesRef.current;
      const prevPhone = customerPhoneRef.current;
      const prevPartner = deliveryPartnerRef.current;
      const prevAddress = deliveryAddressRef.current;
      const prevCharge = deliveryChargeRef.current;
      const prevToken = tokenNumberRef.current;

      const latestCarts = { ...tableCartsRef.current };
      if (prevLines.length > 0 || prevWaiter || prevNotes) {
        latestCarts[prevKey] = {
          orderLines: prevLines,
          waiter: prevWaiter,
          orderNotes: prevNotes,
          customerPhone: prevPhone,
          deliveryPartner: prevPartner,
          deliveryAddress: prevAddress,
          deliveryCharge: prevCharge,
          tokenNumber: prevToken,
        };
      } else {
        delete latestCarts[prevKey];
      }
      setTableCarts(latestCarts);
      tableCartsRef.current = latestCarts;
      if (selectedCompany?.id) {
        try {
          localStorage.setItem(
            `pos_restaurant_table_carts_${selectedCompany.id}`,
            JSON.stringify(latestCarts),
          );
        } catch {}
      }

      // 2. Set new table and mode
      setSelectedTable(table);
      setOrderMode("dine-in");

      // 3. Immediately switch cart to target table's cached draft to prevent race conditions
      const targetDraft = latestCarts[`table_${table.id}`];
      setOrderLines(targetDraft?.orderLines ?? []);
      setWaiter(targetDraft?.waiter ?? "");
      setOrderNotes(targetDraft?.orderNotes ?? "");

      // 4. Load kitchen orders and current bill from server (and merge with target draft)
      loadKitchenOrders(table.id);
      await loadCurrentBill(table.id, targetDraft);

      if (typeof window !== "undefined" && window.innerWidth < 1024) {
        setMobileSection("menu");
      }
    },
    [getCartKey, loadKitchenOrders, loadCurrentBill, selectedCompany?.id],
  );

  const loadKds = React.useCallback(async () => {
    try {
      const res = await posRestaurantService.listAllKitchenOrders(kdsStationFilter);
      const orders = res.data ?? [];

      // Detect newly arrived KOT tickets to chime alert the kitchen
      if (isKdsInitializedRef.current) {
        const newOrders = orders.filter(
          (o) => o.status === "PENDING" && !knownKdsOrderIdsRef.current.has(o.id),
        );
        if (newOrders.length > 0) {
          if (kdsSoundEnabled) {
            playKitchenChime();
          }
          const sample = newOrders[0];
          const ticketLabel = sample ? sample.kotNumber || `KOT #${sample.id}` : "Order";
          toast.info(`🔔 New Kitchen Order! ${ticketLabel} received (${newOrders.length} new)`);
        }
      } else {
        isKdsInitializedRef.current = true;
      }
      knownKdsOrderIdsRef.current = new Set(orders.map((o) => o.id));

      setKdsOrders(orders);
      const linesMap: Record<number, KitchenOrderLine[]> = {};
      await Promise.all(
        orders.map(async (o) => {
          try {
            const lr = await posRestaurantService.listKitchenOrderLines(o.id, kdsStationFilter);
            linesMap[o.id] = lr.data ?? [];
          } catch {
            linesMap[o.id] = [];
          }
        }),
      );
      setKdsLines(linesMap);
    } catch {
      toast.error("Failed to load kitchen orders");
    }
  }, [kdsStationFilter, kdsSoundEnabled, playKitchenChime]);

  const loadModifierPresets = React.useCallback(async () => {
    try {
      const res = await posRestaurantService.getModifierPresets();
      setModifierPresets(res.data ?? []);
    } catch {
      // ignore
    }
  }, []);

  React.useEffect(() => {
    if (capabilities.orderTypes && capabilities.serviceSelection) {
      loadTables();
      loadModifierPresets();
    }
  }, [capabilities.orderTypes, capabilities.serviceSelection, loadTables, loadModifierPresets]);

  React.useEffect(() => {
    const companyId = selectedCompany?.id;
    if (!companyId || !tenantId) return;
    axiosInstance
      .get("/pos/company-config", { params: { tenantId, companyId } })
      .then((res) => {
        if (res.data) {
          setPosConfig({
            id: res.data.id ?? null,
            serviceChargePercent: res.data.serviceChargePercent,
            enabledPaymentMethods: res.data.enabledPaymentMethods,
            cashRounding: res.data.cashRounding,
            tipHandling: res.data.tipHandling,
          });
          if (res.data.restaurantSettings) {
            try {
              const parsed = JSON.parse(res.data.restaurantSettings);
              setSettings((prev) => ({ ...prev, ...parsed }));
            } catch {
              // keep defaults
            }
          }
        }
      })
      .catch(() => {
        // keep defaults
      });
  }, [selectedCompany?.id, tenantId]);

  React.useEffect(() => {
    if (orderMode === "dine-in" && settings.dineIn === false) {
      if (settings.takeaway !== false) {
        handleSwitchOrderMode("takeaway");
      } else if (settings.delivery === true) {
        handleSwitchOrderMode("delivery");
      }
    } else if (orderMode === "takeaway" && settings.takeaway === false) {
      if (settings.dineIn !== false) {
        handleSwitchOrderMode("dine-in");
      } else if (settings.delivery === true) {
        handleSwitchOrderMode("delivery");
      }
    } else if (orderMode === "delivery" && !settings.delivery) {
      if (settings.dineIn !== false) {
        handleSwitchOrderMode("dine-in");
      } else if (settings.takeaway !== false) {
        handleSwitchOrderMode("takeaway");
      }
    }
    // Intentionally triggered only when settings flags change so active mode/table switches don't re-run fallback logic
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [settings.dineIn, settings.takeaway, settings.delivery]);

  React.useEffect(() => {
    if (activeTab === "kds") {
      loadKds();
      const interval = setInterval(() => {
        loadKds();
      }, 5000);
      return () => clearInterval(interval);
    }
  }, [activeTab, loadKds]);

  React.useEffect(() => {
    if (!settings.tableManagement) {
      setActiveTab("menu");
    }
  }, [settings.tableManagement]);

  // Online / Offline Status Detection
  React.useEffect(() => {
    setIsOnline(typeof window !== "undefined" ? window.navigator.onLine : true);
    const handleOnline = () => {
      setIsOnline(true);
      toast.success("Network connection restored");
    };
    const handleOffline = () => {
      setIsOnline(false);
      toast.warning("Offline mode active. Your draft cart is safely saved locally.");
    };
    window.addEventListener("online", handleOnline);
    window.addEventListener("offline", handleOffline);
    return () => {
      window.removeEventListener("online", handleOnline);
      window.removeEventListener("offline", handleOffline);
    };
  }, []);

  // Restore per-table and mode draft carts on company load
  React.useEffect(() => {
    if (!selectedCompany?.id) return;
    const storageKey = `pos_restaurant_table_carts_${selectedCompany.id}`;
    try {
      const saved = localStorage.getItem(storageKey);
      if (saved) {
        const parsed = JSON.parse(saved);
        if (parsed && typeof parsed === "object") {
          setTableCarts(parsed);
          tableCartsRef.current = parsed;

          // If currently in a mode or table, restore its lines
          const initialKey = getCartKey(selectedTableRef.current, orderModeRef.current);
          if (parsed[initialKey]?.orderLines && orderLinesRef.current.length === 0) {
            setOrderLines(parsed[initialKey].orderLines);
            if (parsed[initialKey].waiter) setWaiter(parsed[initialKey].waiter);
            if (parsed[initialKey].orderNotes) setOrderNotes(parsed[initialKey].orderNotes);
          }
        }
      }
    } catch {
      // ignore
    }
  }, [selectedCompany?.id, getCartKey]);

  // Synchronize active cart changes into tableCarts & localStorage
  React.useEffect(() => {
    if (!selectedCompany?.id) return;
    const key = getCartKey(selectedTable, orderMode);
    setTableCarts((prev) => {
      const existing = prev[key];
      if (
        existing &&
        existing.orderLines === orderLines &&
        existing.waiter === waiter &&
        existing.orderNotes === orderNotes &&
        existing.customerPhone === customerPhone &&
        existing.deliveryPartner === deliveryPartner &&
        existing.deliveryAddress === deliveryAddress &&
        existing.deliveryCharge === deliveryCharge &&
        existing.tokenNumber === tokenNumber
      ) {
        return prev;
      }
      const updated = { ...prev };
      if (orderLines.length > 0 || waiter || orderNotes || customerPhone || deliveryAddress) {
        updated[key] = {
          orderLines,
          waiter,
          orderNotes,
          customerPhone,
          deliveryPartner,
          deliveryAddress,
          deliveryCharge,
          tokenNumber,
        };
      } else {
        delete updated[key];
      }
      tableCartsRef.current = updated;
      try {
        localStorage.setItem(
          `pos_restaurant_table_carts_${selectedCompany.id}`,
          JSON.stringify(updated),
        );
      } catch {}
      return updated;
    });
  }, [
    orderLines,
    waiter,
    orderNotes,
    customerPhone,
    deliveryPartner,
    deliveryAddress,
    deliveryCharge,
    tokenNumber,
    selectedTable,
    orderMode,
    selectedCompany?.id,
    getCartKey,
  ]);

  const floors = React.useMemo(() => {
    const sections = new Set<string>();
    tables.forEach((t) => sections.add(t.section || "Main Floor"));
    if (sections.size === 0) sections.add("Main Floor");
    return ["all", ...Array.from(sections)];
  }, [tables]);

  const filteredTables = tables.filter(
    (t) => floor === "all" || (t.section || "Main Floor") === floor,
  );

  const displayItems = React.useMemo(() => {
    const list: Array<{
      id: string | number;
      itemId: number;
      itemName: string;
      itemCode: string;
      uomCode?: string | null;
      defaultPrice: number | null;
      category: string;
      isQuickItem: boolean;
      taxabilityType?: string | null;
      vatRate?: number | null;
      defaultCourse: number;
    }> = [];
    const seenIds = new Set<number>();

    (quickItems ?? []).forEach((q) => {
      const catItem = catalogData?.content?.find((it) => it.id === q.itemId);
      // Skip non-sellable raw materials or consumables if mistakenly mapped
      if (
        catItem &&
        (catItem.isSellable === false ||
          catItem.itemType === "RAW_MATERIAL" ||
          catItem.itemType === "CONSUMABLE")
      ) {
        return;
      }
      seenIds.add(q.itemId);
      const taxability = catItem?.taxabilityType ?? "TAXABLE";
      const isTaxable = isCompanyVatRegistered && taxability === "TAXABLE";
      list.push({
        id: `quick-${q.id}`,
        itemId: q.itemId,
        itemName: q.itemName,
        itemCode: q.itemCode,
        uomCode: q.uomCode,
        defaultPrice: q.defaultPrice,
        category: "Quick Picks",
        isQuickItem: true,
        taxabilityType: isCompanyVatRegistered ? taxability : "EXEMPT",
        vatRate: isTaxable ? (catItem?.vatRate ?? 13) : 0,
        defaultCourse: resolveDefaultCourse(catItem?.categoryName, q.itemName),
      });
    });

    (catalogData?.content ?? [])
      .filter(
        (it) =>
          it.isSellable !== false && it.itemType !== "RAW_MATERIAL" && it.itemType !== "CONSUMABLE",
      )
      .forEach((it) => {
        if (!seenIds.has(it.id)) {
          const taxability = it.taxabilityType ?? "TAXABLE";
          const isTaxable = isCompanyVatRegistered && taxability === "TAXABLE";
          list.push({
            id: `catalog-${it.id}`,
            itemId: it.id,
            itemName: it.nameEn,
            itemCode: it.sku,
            uomCode: it.uomCode,
            defaultPrice: it.sellingPrice,
            category: it.categoryName || "General",
            isQuickItem: false,
            taxabilityType: isCompanyVatRegistered ? taxability : "EXEMPT",
            vatRate: isTaxable ? (it.vatRate ?? 13) : 0,
            defaultCourse: resolveDefaultCourse(it.categoryName, it.nameEn),
          });
        }
      });

    return list;
  }, [quickItems, catalogData?.content, isCompanyVatRegistered]);

  const categories = React.useMemo(() => {
    const cats = new Set<string>();
    if (quickItems && quickItems.length > 0) {
      cats.add("Quick Picks");
    }
    displayItems.forEach((it) => {
      if (it.category && it.category !== "Quick Picks") {
        cats.add(it.category);
      }
    });
    return ["ALL", ...Array.from(cats)];
  }, [quickItems, displayItems]);

  const filteredItems = React.useMemo(() => {
    const term = search.trim().toLowerCase();
    return displayItems.filter((item) => {
      const matchesSearch =
        !term ||
        item.itemName.toLowerCase().includes(term) ||
        item.itemCode.toLowerCase().includes(term);
      const matchesCategory =
        selectedCategory === "ALL" ||
        (selectedCategory === "Quick Picks" && item.isQuickItem) ||
        item.category === selectedCategory;
      return matchesSearch && matchesCategory;
    });
  }, [displayItems, search, selectedCategory]);

  const addToOrder = async (item: {
    itemId: number;
    itemName: string;
    itemCode: string;
    defaultPrice: number | null;
    taxabilityType?: string | null;
    vatRate?: number | null;
    defaultCourse?: number;
  }) => {
    let price = item.defaultPrice;
    let taxType = item.taxabilityType || "TAXABLE";
    let vRate = item.vatRate;
    // A missing or zero price is not sellable as-is: resolve the current
    // catalogue price through the scan path. If that fails, reject the line
    // instead of inserting a Rs. 0.00 row the cashier cannot bill.
    if (price == null || price <= 0) {
      try {
        const scanned = await scanItem(item.itemCode).unwrap();
        price = scanned.unitPrice;
        taxType = scanned.vatType;
        vRate = scanned.vatRate;
      } catch {
        toast.error(
          `Could not resolve a price for '${item.itemName}'. Set a selling price in the catalogue.`,
        );
        return;
      }
    }
    const isTaxable = isCompanyVatRegistered && taxType === "TAXABLE";
    if (!isTaxable) {
      vRate = 0;
      if (!isCompanyVatRegistered) {
        taxType = "EXEMPT";
      }
    }
    const targetCourse = item.defaultCourse || 1;

    // Auto-occupy if table was currently marked FREE
    if (selectedTable && selectedTable.status === "FREE") {
      posRestaurantService
        .occupy(selectedTable.id)
        .then((res) => {
          const updated: PosTable = {
            ...selectedTable,
            status: "OCCUPIED" as const,
            currentSessionId: res.data?.id ?? selectedTable.currentSessionId,
          };
          setSelectedTable(updated);
          selectedTableRef.current = updated;
          loadTables();
        })
        .catch(() => {});
    }

    setOrderLines((prev) => {
      const existing = prev.find(
        (l) => l.itemId === item.itemId && !l.isExistingKot && !l.modifiers,
      );
      if (existing) {
        return prev.map((l) => (l === existing ? { ...l, qty: l.qty + 1 } : l));
      }
      return [
        ...prev,
        {
          itemId: item.itemId,
          name: item.itemName,
          price: price ?? 0,
          qty: 1,
          isExistingKot: false,
          course: targetCourse,
          modifierPrice: 0,
          taxabilityType: taxType,
          vatRate: vRate,
        },
      ];
    });
  };

  const updateQty = (index: number, delta: number) => {
    setOrderLines((prev) =>
      prev
        .map((l, idx) => (idx === index ? { ...l, qty: Math.max(0, l.qty + delta) } : l))
        .filter((l) => l.qty > 0),
    );
  };

  const removeLine = (index: number) => {
    setOrderLines((prev) => prev.filter((_, idx) => idx !== index));
  };

  // Subtotal incorporates modifierPrice add-ons
  const rawSubtotal = orderLines.reduce(
    (s, l) => s + (l.price + (l.modifierPrice || 0)) * l.qty,
    0,
  );

  // Partition into taxable vs non-taxable base based on company VAT status and item taxability
  let taxableSubtotal = 0;
  let nonTaxableSubtotal = 0;

  orderLines.forEach((line) => {
    const lineTotal = (line.price + (line.modifierPrice || 0)) * line.qty;
    const taxType = (line.taxabilityType || "TAXABLE").toUpperCase();
    if (isCompanyVatRegistered && taxType === "TAXABLE") {
      taxableSubtotal += lineTotal;
    } else {
      nonTaxableSubtotal += lineTotal;
    }
  });

  // Live Hospitality Calculation
  let computedDiscount = 0;
  if (discountType === "5%") computedDiscount = rawSubtotal * 0.05;
  else if (discountType === "10%") computedDiscount = rawSubtotal * 0.1;
  else if (discountType === "15%") computedDiscount = rawSubtotal * 0.15;
  else if (discountType === "CUSTOM") computedDiscount = Number(customDiscountValue) || 0;
  computedDiscount = Math.min(computedDiscount, rawSubtotal);

  const taxableRatio = rawSubtotal > 0 ? taxableSubtotal / rawSubtotal : 0;
  const discountOnTaxable = computedDiscount * taxableRatio;
  const netTaxableAfterDiscount = Math.max(0, taxableSubtotal - discountOnTaxable);
  const netNonTaxableAfterDiscount = Math.max(
    0,
    nonTaxableSubtotal - (computedDiscount - discountOnTaxable),
  );
  const netAfterDiscount = netTaxableAfterDiscount + netNonTaxableAfterDiscount;

  const configuredScPercent =
    posConfig?.serviceChargePercent != null ? Number(posConfig.serviceChargePercent) : 10;
  const serviceChargeAmount =
    applyServiceCharge && configuredScPercent > 0
      ? Math.round(((netAfterDiscount * configuredScPercent) / 100) * 100) / 100
      : 0;

  let vatAmount = 0;
  let taxableBase = 0;
  if (isCompanyVatRegistered && applyVat && taxableSubtotal > 0) {
    const serviceChargeOnTaxable =
      netAfterDiscount > 0 ? serviceChargeAmount * (netTaxableAfterDiscount / netAfterDiscount) : 0;
    taxableBase = netTaxableAfterDiscount + serviceChargeOnTaxable;
    vatAmount = Math.round(taxableBase * 0.13 * 100) / 100;
  }

  const effectiveDeliveryCharge = orderMode === "delivery" ? Number(deliveryCharge) || 0 : 0;
  const unroundedPayableTotal =
    Math.round(
      (netAfterDiscount + serviceChargeAmount + vatAmount + effectiveDeliveryCharge) * 100,
    ) / 100;
  const applyCashRounding = (posConfig?.cashRounding ?? true) && selectedPaymentMethod === "CASH";
  const finalPayableTotal = applyCashRounding
    ? Math.round(unroundedPayableTotal)
    : unroundedPayableTotal;
  const cashRoundingDifference =
    Math.round((finalPayableTotal - unroundedPayableTotal) * 100) / 100;

  const {
    data: enabledGatewayProviders = [],
    isFetching: loadingGatewayProviders,
  } = useGetEnabledProvidersForBranchQuery(
    {
      companyId: selectedCompany?.id ?? 0,
      branchId: activeBranchId ?? undefined,
    },
    {
      skip:
        !isPaymentOpen ||
        !selectedCompany?.id ||
        selectedPaymentMethod !== "DIGITAL_WALLET",
    },
  );
  const hasEnabledGatewayProviders = enabledGatewayProviders.length > 0;
  const hasDynamicGatewayProviders = enabledGatewayProviders.some(
    (p) =>
      (p.provider === "FONEPAY" || p.provider === "ESEWA" || p.provider === "KHALTI") &&
      p.qrMode !== "STATIC_QR",
  );
  const isDigitalAmountPositive = unroundedPayableTotal > 0;
  const isDigitalSettlementBlocked =
    selectedPaymentMethod === "DIGITAL_WALLET" &&
    (loadingGatewayProviders ||
      !isDigitalAmountPositive ||
      (hasDynamicGatewayProviders && verifiedGatewayPayment?.status !== "CONFIRMED"));

  React.useEffect(() => {
    setVerifiedGatewayPayment(null);
    setIsGatewayModalOpen(false);
    if (lastGatewayRefString.current) {
      setSettlementRef((prev) => (prev === lastGatewayRefString.current ? "" : prev));
      lastGatewayRefString.current = null;
    }
    setIdempotencyKey(crypto.randomUUID());
  }, [isPaymentOpen, selectedPaymentMethod, unroundedPayableTotal]);

  // Tender & change calculations
  const tenderedVal = Number(amountTenderedInput);
  const hasTendered = amountTenderedInput.trim() !== "" && !isNaN(tenderedVal);
  const cashChange = hasTendered ? Math.max(0, tenderedVal - finalPayableTotal) : 0;
  const isCashShort =
    selectedPaymentMethod === "CASH" && hasTendered && tenderedVal < finalPayableTotal;
  const splitCashNum = Number(splitCash) || 0;
  const splitQrNum = Number(splitQr) || 0;
  const splitCardNum = Number(splitCard) || 0;
  const splitDigitalNum = splitQrNum + splitCardNum;
  const splitTenderTotal = splitCashNum + splitDigitalNum;
  const splitCreditRemainder = Math.max(0, finalPayableTotal - splitTenderTotal);
  const splitTenderExceedsTotal = splitTenderTotal > finalPayableTotal + 0.00001;
  const splitTenderNegative = splitCashNum < 0 || splitQrNum < 0 || splitCardNum < 0;
  const splitRequiresCustomer = selectedPaymentMethod === "SPLIT" && splitCreditRemainder > 0.00001;
  const requiresRegisteredCustomer = selectedPaymentMethod === "CREDIT" || splitRequiresCustomer;
  const hasRegisteredCustomer = !!selectedCustomer && settlementCustomerId !== "walk-in";
  const customerCreditLimit = selectedCustomer?.creditLimit;
  const currentReceivable = Math.max(0, Number(selectedCustomerStatement?.closingBalance ?? 0));
  const availableCredit = customerCreditLimit == null
    ? null
    : Math.max(0, Number(customerCreditLimit) - currentReceivable);

  const pendingLines = orderLines.filter((l) => !l.isExistingKot);

  // Modifiers Dialog Handling
  const handleOpenModifierDialog = (index: number) => {
    const line = orderLines[index];
    if (!line || line.isExistingKot) return;
    setCustomizingLineIndex(index);
    const existingTags = line.modifiers
      ? line.modifiers
          .split(",")
          .map((s) => s.trim())
          .filter(Boolean)
      : [];
    setSelectedModifierTags(existingTags);
    setCustomInstruction("");
    setIsModifierDialogOpen(true);
  };

  const toggleModifierOption = (
    option: { name: string; priceDelta: number },
    multiple: boolean,
  ) => {
    const formatted =
      option.priceDelta > 0 ? `${option.name} (+Rs. ${option.priceDelta})` : option.name;
    setSelectedModifierTags((prev) => {
      if (prev.includes(formatted)) {
        return prev.filter((t) => t !== formatted);
      } else {
        if (!multiple) {
          // Find if another option from this preset was already selected, and swap it
          const cleanName = option.name;
          const filtered = prev.filter((t) => !t.startsWith(cleanName));
          return [...filtered, formatted];
        }
        return [...prev, formatted];
      }
    });
  };

  const handleApplyModifiers = () => {
    if (customizingLineIndex == null) return;
    const allTags = [...selectedModifierTags];
    if (customInstruction.trim()) {
      allTags.push(`Note: ${customInstruction.trim()}`);
    }

    // Compute total modifier price
    let totalModifierPrice = 0;
    modifierPresets.forEach((group) => {
      group.options.forEach((opt) => {
        const formatted = opt.priceDelta > 0 ? `${opt.name} (+Rs. ${opt.priceDelta})` : opt.name;
        if (allTags.includes(formatted)) {
          totalModifierPrice += Number(opt.priceDelta) || 0;
        }
      });
    });

    setOrderLines((prev) =>
      prev.map((l, idx) =>
        idx === customizingLineIndex
          ? {
              ...l,
              modifiers: allTags.length > 0 ? allTags.join(", ") : undefined,
              modifierPrice: totalModifierPrice,
            }
          : l,
      ),
    );
    setIsModifierDialogOpen(false);
    setCustomizingLineIndex(null);
  };

  // KOT Ticket Print Dialog Handling
  const handleViewTicket = async (orderId: number) => {
    setLoadingTicket(true);
    setIsTicketDialogOpen(true);
    try {
      const res = await posRestaurantService.getKitchenTicket(orderId);
      setCurrentTicket(res.data);
    } catch {
      toast.error("Failed to load KOT ticket");
      setIsTicketDialogOpen(false);
    } finally {
      setLoadingTicket(false);
    }
  };

  const handleOccupy = async () => {
    if (!selectedTable) return;
    try {
      const res = await posRestaurantService.occupy(selectedTable.id);
      toast.success(`Table ${selectedTable.tableNumber} occupied`);
      const updated: PosTable = {
        ...selectedTable,
        status: "OCCUPIED" as const,
        currentSessionId: res.data?.id ?? selectedTable.currentSessionId,
      };
      setSelectedTable(updated);
      selectedTableRef.current = updated;
      await loadTables();
    } catch {
      toast.error("Failed to occupy table");
    }
  };

  const handleFree = async () => {
    if (!selectedTable) return;
    try {
      await posRestaurantService.free(selectedTable.id);
      toast.success(`Table ${selectedTable.tableNumber} freed`);
      const freeKey = `table_${selectedTable.id}`;
      setTableCarts((prev) => {
        const updated = { ...prev };
        delete updated[freeKey];
        tableCartsRef.current = updated;
        if (selectedCompany?.id) {
          try {
            localStorage.setItem(
              `pos_restaurant_table_carts_${selectedCompany.id}`,
              JSON.stringify(updated),
            );
          } catch {}
        }
        return updated;
      });
      setSelectedTable(null);
      selectedTableRef.current = null;
      setCurrentBill(null);
      setOrderLines([]);
      await loadTables();
    } catch {
      toast.error("Failed to free table");
    }
  };

  const handleMarkOrdered = async () => {
    if (!selectedTable) return;
    try {
      const res = await posRestaurantService.markOrdered(selectedTable.id);
      toast.success("Table marked ordered");
      const updated = res.data ?? { ...selectedTable, status: "ORDERED" as const };
      setSelectedTable(updated);
      selectedTableRef.current = updated;
      await loadTables();
    } catch {
      toast.error("Failed to update table");
    }
  };

  const handleMarkCleaning = async () => {
    if (!selectedTable) return;
    try {
      const res = await posRestaurantService.markCleaning(selectedTable.id);
      toast.success("Table marked cleaning");
      const updated = res.data ?? { ...selectedTable, status: "CLEANING" as const };
      setSelectedTable(updated);
      selectedTableRef.current = updated;
      await loadTables();
    } catch {
      toast.error("Failed to update table");
    }
  };

  const handleBootstrapTables = async () => {
    try {
      const res = await posRestaurantService.bootstrapTables(activeBranchId);
      toast.success(`Bootstrapped ${res.data?.length ?? 10} default tables`);
      await loadTables();
    } catch {
      toast.error("Failed to bootstrap tables");
    }
  };

  const handleOpenAddTable = () => {
    setEditingTableId(null);
    setTableForm({ tableNumber: `T-${tables.length + 1}`, capacity: 4, section: "Main Floor" });
    setIsTableModalOpen(true);
  };

  const handleOpenEditTable = (table: PosTable) => {
    setEditingTableId(table.id);
    setTableForm({
      tableNumber: table.tableNumber,
      capacity: table.capacity,
      section: table.section || "Main Floor",
    });
    setIsTableModalOpen(true);
  };

  const handleSaveTable = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!tableForm.tableNumber.trim()) {
      toast.error("Table number is required");
      return;
    }
    setSavingTable(true);
    try {
      if (editingTableId != null) {
        await posRestaurantService.updateTable(editingTableId, {
          ...tableForm,
          branchId: activeBranchId ?? undefined,
        });
        toast.success("Table updated");
      } else {
        await posRestaurantService.createTable({
          ...tableForm,
          branchId: activeBranchId ?? undefined,
        });
        toast.success("Table created");
      }
      setIsTableModalOpen(false);
      await loadTables();
    } catch (err: unknown) {
      const msg =
        (err as { response?: { data?: { message?: string } } })?.response?.data?.message ||
        "Failed to save table";
      toast.error(msg);
    } finally {
      setSavingTable(false);
    }
  };

  const handleDeleteTable = async (tableId: number) => {
    if (!confirm("Are you sure you want to delete this table?")) return;
    try {
      await posRestaurantService.deleteTable(tableId);
      toast.success("Table deleted");
      const delKey = `table_${tableId}`;
      setTableCarts((prev) => {
        const updated = { ...prev };
        delete updated[delKey];
        tableCartsRef.current = updated;
        if (selectedCompany?.id) {
          try {
            localStorage.setItem(
              `pos_restaurant_table_carts_${selectedCompany.id}`,
              JSON.stringify(updated),
            );
          } catch {}
        }
        return updated;
      });
      if (selectedTable?.id === tableId) {
        setSelectedTable(null);
        selectedTableRef.current = null;
        setCurrentBill(null);
        setOrderLines([]);
      }
      await loadTables();
    } catch (err: unknown) {
      const msg =
        (err as { response?: { data?: { message?: string } } })?.response?.data?.message ||
        "Failed to delete table";
      toast.error(msg);
    }
  };

  const handleTransferTable = async () => {
    if (!selectedTable || !targetTransferTableId) return;
    const toId = Number(targetTransferTableId);
    setTransferring(true);
    try {
      await posRestaurantService.transferTable(selectedTable.id, toId);
      toast.success(`Table ${selectedTable.tableNumber} shifted successfully`);
      setIsTransferOpen(false);
      setTargetTransferTableId("");

      const fromKey = `table_${selectedTable.id}`;
      const toKey = `table_${toId}`;
      setTableCarts((prev) => {
        const updated = { ...prev };
        if (updated[fromKey]) {
          updated[toKey] = updated[fromKey];
          delete updated[fromKey];
        }
        tableCartsRef.current = updated;
        if (selectedCompany?.id) {
          try {
            localStorage.setItem(
              `pos_restaurant_table_carts_${selectedCompany.id}`,
              JSON.stringify(updated),
            );
          } catch {}
        }
        return updated;
      });

      await loadTables();
      const updatedTarget = tables.find((t) => t.id === toId);
      if (updatedTarget) {
        handleSelectTable(updatedTarget);
      } else {
        setSelectedTable(null);
        selectedTableRef.current = null;
        setCurrentBill(null);
      }
    } catch (err: unknown) {
      const msg =
        (err as { response?: { data?: { message?: string } } })?.response?.data?.message ||
        "Failed to transfer table";
      toast.error(msg);
    } finally {
      setTransferring(false);
    }
  };

  const handleMergeTable = async () => {
    if (!selectedTable || !targetMergeTableId) return;
    const intoId = Number(targetMergeTableId);
    setMerging(true);
    try {
      await posRestaurantService.mergeTables(selectedTable.id, intoId);
      toast.success(`Table ${selectedTable.tableNumber} merged successfully`);
      setIsMergeOpen(false);
      setTargetMergeTableId("");

      const fromKey = `table_${selectedTable.id}`;
      const intoKey = `table_${intoId}`;
      setTableCarts((prev) => {
        const updated = { ...prev };
        if (updated[fromKey]) {
          const fromLines = updated[fromKey].orderLines ?? [];
          const intoLines = updated[intoKey]?.orderLines ?? [];
          updated[intoKey] = {
            orderLines: [...intoLines, ...fromLines],
            waiter: updated[intoKey]?.waiter || updated[fromKey]?.waiter,
            orderNotes: [updated[intoKey]?.orderNotes, updated[fromKey]?.orderNotes]
              .filter(Boolean)
              .join("; "),
          };
          delete updated[fromKey];
        }
        tableCartsRef.current = updated;
        if (selectedCompany?.id) {
          try {
            localStorage.setItem(
              `pos_restaurant_table_carts_${selectedCompany.id}`,
              JSON.stringify(updated),
            );
          } catch {}
        }
        return updated;
      });

      await loadTables();
      const updatedTarget = tables.find((t) => t.id === intoId);
      if (updatedTarget) {
        handleSelectTable(updatedTarget);
      } else {
        setSelectedTable(null);
        selectedTableRef.current = null;
        setCurrentBill(null);
      }
    } catch (err: unknown) {
      const msg =
        (err as { response?: { data?: { message?: string } } })?.response?.data?.message ||
        "Failed to merge table";
      toast.error(msg);
    } finally {
      setMerging(false);
    }
  };

  const handleQuickAddCustomer = async () => {
    setQuickAddError(null);
    const name = quickAddName.trim();
    const phone = quickAddPhone.trim();
    const pan = quickAddPan.trim();
    const creditLimit = quickAddCreditLimit.trim();

    if (!name) {
      setQuickAddError("Customer name is required.");
      return;
    }
    if (!phone) {
      setQuickAddError("Phone number is required.");
      return;
    }
    if (pan && !/^\d{9}$/.test(pan)) {
      setQuickAddError("PAN / VAT number must contain exactly 9 digits.");
      return;
    }
    if (creditLimit && (!Number.isFinite(Number(creditLimit)) || Number(creditLimit) < 0)) {
      setQuickAddError("Credit limit must be zero or greater.");
      return;
    }

    const payload: CreateCustomerRequest = {
      name,
      code: `POS-${Date.now().toString(36).toUpperCase()}-${Math.random().toString(36).slice(2, 6).toUpperCase()}`,
      type: "RETAIL",
      phone,
      panNumber: pan || undefined,
      vatRegistered: Boolean(pan),
      creditLimit: creditLimit ? Number(creditLimit) : undefined,
      currency: "NPR",
    };

    try {
      const created = await createCustomer(payload).unwrap();
      setQuickAddedCustomer(created);
      setSettlementCustomerId(String(created.id));
      setCustomerPan(created.panNumber ?? "");
      setQuickAddOpen(false);
      setQuickAddName("");
      setQuickAddPhone("");
      setQuickAddPan("");
      setQuickAddCreditLimit("");
      setQuickAddError(null);
      toast.success(`Customer ${created.name} added and selected`);
    } catch (error: unknown) {
      setQuickAddError(getApiErrorMessage(error));
    }
  };

  const handleFireKot = async () => {
    if (sendingKot || pendingLines.length === 0) return;
    if (orderMode === "dine-in" && !selectedTable) return;
    setSendingKot(true);
    const lines = pendingLines.map((l) => ({
      itemId: l.itemId,
      itemName: l.name,
      quantity: l.qty,
      notes: orderNotes.trim() || null,
      course: l.course || 1,
      station: l.station || undefined,
      modifiers: l.modifiers || null,
      modifierPrice: l.modifierPrice || 0,
    }));
    try {
      if (orderMode === "takeaway" || orderMode === "delivery") {
        const res = await posRestaurantService.fireGeneralKitchenOrder(
          waiter || null,
          lines,
          {
            orderType: orderMode.toUpperCase(),
            tokenNumber: tokenNumber.trim() || undefined,
            deliveryPartner:
              orderMode === "delivery" ? deliveryPartner : undefined,
            customerPhone: customerPhone.trim() || undefined,
          },
        );
        if (res.data?.tokenNumber) {
          setTokenNumber(res.data.tokenNumber);
        }
        setOrderLines((prev) => prev.map((l) => ({ ...l, isExistingKot: true })));
        if (res.data?.id) {
          handleViewTicket(res.data.id);
        }
      } else if (selectedTable) {
        const res = await posRestaurantService.fireKitchenOrder(
          selectedTable.id,
          waiter || null,
          lines,
        );
        await posRestaurantService.markOrdered(selectedTable.id);
        await loadKitchenOrders(selectedTable.id);
        await loadCurrentBill(selectedTable.id);
        if (res.data?.id) {
          handleViewTicket(res.data.id);
        }
      }
      toast.success(`Fired KOT with ${pendingLines.length} item(s)`);
      setOrderNotes("");
      await loadTables();
    } catch (err: unknown) {
      const msg =
        (err as { data?: { message?: string }; message?: string })?.data
          ?.message ||
        (err as { message?: string })?.message ||
        "Failed to send order to kitchen";
      toast.error(msg);
    } finally {
      setSendingKot(false);
    }
  };

  const handleOpenSettlement = () => {
    if (orderLines.length === 0) {
      toast.error("Add at least one item before checkout");
      return;
    }
    setDiscountType("NONE");
    setCustomDiscountValue("");
    setDiscountReason("");
    setApplyServiceCharge(true);
    setApplyVat(isCompanyVatRegistered);
    setSelectedPaymentMethod("CASH");
    setAmountTenderedInput("");
    setSettlementRef("");
    setRoomNumber("");
    setGuestName("");
    setSplitCash("");
    setSplitQr("");
    setSplitCard("");
    setSettlementCustomerId("walk-in");
    setCustomerPan("");
    setIdempotencyKey(crypto.randomUUID());
    setIsGatewayModalOpen(false);
    setVerifiedGatewayPayment(null);
    setIsPaymentOpen(true);
  };

  const handleExecuteCheckout = async (overridePaymentReference?: string) => {
    if (checkingOut) return;
    const explicitRef =
      typeof overridePaymentReference === "string"
        ? overridePaymentReference.trim()
        : "";
    if (
      selectedPaymentMethod === "DIGITAL_WALLET" &&
      hasDynamicGatewayProviders &&
      verifiedGatewayPayment?.status !== "CONFIRMED" &&
      !explicitRef
    ) {
      toast.error("Complete the dynamic gateway payment confirmation before settling this bill.");
      return;
    }
    if (!session) {
      toast.error("No open POS session. Please open a session first.");
      return;
    }
    if (orderLines.length === 0) {
      toast.error("Add at least one item before checkout.");
      return;
    }
    if (selectedPaymentMethod === "CASH" && isCashShort) {
      toast.error("Tendered cash is less than the total due amount.");
      return;
    }
    if (selectedPaymentMethod === "ROOM_CHARGE" && !roomNumber.trim()) {
      toast.error("Please enter the hotel guest room number.");
      return;
    }

    setCheckingOut(true);
    const key = idempotencyKey ?? crypto.randomUUID();
    const selectedCust = (customerList ?? []).find((c) => String(c.id) === settlementCustomerId);
    const splitDetails =
      selectedPaymentMethod === "SPLIT"
        ? `Cash: Rs. ${splitCashNum.toFixed(2)}, Fonepay/QR: Rs. ${splitQrNum.toFixed(2)}, Card: Rs. ${splitCardNum.toFixed(2)}, Credit/Due: Rs. ${splitCreditRemainder.toFixed(2)}`
        : undefined;
    if (selectedPaymentMethod === "CREDIT" && !hasRegisteredCustomer) {
      toast.error("Select a registered customer for Credit / Due billing");
      setCheckingOut(false);
      return;
    }
    if (selectedPaymentMethod === "SPLIT" && splitTenderNegative) {
      toast.error("Split tender amounts cannot be negative");
      setCheckingOut(false);
      return;
    }
    if (selectedPaymentMethod === "SPLIT" && splitTenderExceedsTotal) {
      toast.error("Split tender amounts cannot exceed the bill total");
      setCheckingOut(false);
      return;
    }
    if (splitRequiresCustomer && !hasRegisteredCustomer) {
      toast.error("Select a registered customer for the Credit / Due remainder");
      setCheckingOut(false);
      return;
    }

    try {
      const payload: CheckoutRequest = {
        sessionId: session.id,
        tableId: selectedTable ? selectedTable.id : undefined,
        customerId:
          settlementCustomerId !== "walk-in" && selectedCust ? selectedCust.id : undefined,
        customerName: selectedCust
          ? selectedCust.name
          : selectedPaymentMethod === "ROOM_CHARGE" && guestName.trim()
            ? `Room ${roomNumber.trim()} - ${guestName.trim()}`
            : "Walk-in Customer",
        customerPanNumber: customerPan.trim() || undefined,
        lines: orderLines.map((l) => ({
          itemId: l.itemId,
          quantity: l.qty,
          discountPercentage: 0,
        })),
        paymentMethod: selectedPaymentMethod,
        amountTendered:
          selectedPaymentMethod === "CASH" && hasTendered
            ? tenderedVal
            : selectedPaymentMethod === "DIGITAL_WALLET"
              ? unroundedPayableTotal
              : finalPayableTotal,
        paymentReference:
          explicitRef ||
          settlementRef.trim() ||
          (selectedPaymentMethod === "ROOM_CHARGE"
            ? `Room ${roomNumber.trim()}${guestName.trim() ? ` (${guestName.trim()})` : ""}`
            : selectedPaymentMethod === "CREDIT"
              ? "CREDIT / DUE"
              : undefined),
        notes: orderNotes.trim() || undefined,
        discountAmount: computedDiscount > 0 ? computedDiscount : undefined,
        discountReason:
          computedDiscount > 0 ? discountReason.trim() || `${discountType} discount` : undefined,
        serviceChargeAmount: serviceChargeAmount > 0 ? serviceChargeAmount : undefined,
        roomNumber: selectedPaymentMethod === "ROOM_CHARGE" ? roomNumber.trim() : undefined,
        guestName: selectedPaymentMethod === "ROOM_CHARGE" ? guestName.trim() : undefined,
        splitPaymentDetails: splitDetails,
        splitCashAmount:
          selectedPaymentMethod === "SPLIT" && splitCashNum > 0 ? splitCashNum : undefined,
        // The checkout API groups QR and card legs into its existing digital split field.
        splitDigitalAmount:
          selectedPaymentMethod === "SPLIT" && splitDigitalNum > 0 ? splitDigitalNum : undefined,
        orderType:
          orderMode === "takeaway" ? "TAKEAWAY" : orderMode === "delivery" ? "DELIVERY" : "DINE_IN",
        tokenNumber: tokenNumber.trim() || undefined,
        deliveryPartner: orderMode === "delivery" ? deliveryPartner : undefined,
        deliveryAddress: orderMode === "delivery" ? deliveryAddress.trim() || undefined : undefined,
        customerPhone: customerPhone.trim() || undefined,
        deliveryCharge: effectiveDeliveryCharge > 0 ? effectiveDeliveryCharge : undefined,
      };

      const res = await checkout({
        request: payload,
        idempotencyKey: key,
      }).unwrap();

      toast.success(
        selectedTable
          ? `Bill settled! Table ${selectedTable.tableNumber} is settled and marked for cleaning.`
          : "Bill settled successfully",
      );

      setCompletedTx({
        ...res,
        tableNumber: selectedTable?.tableNumber,
        section: selectedTable?.section,
        waiter: waiter || currentBill?.waiter,
        discountAmount: computedDiscount,
        discountReason:
          discountReason.trim() || (computedDiscount > 0 ? `${discountType} discount` : undefined),
        serviceChargeAmount: serviceChargeAmount,
        vatAmount: vatAmount,
        totalAmount: finalPayableTotal,
        paymentMethod: selectedPaymentMethod,
        amountTendered:
          selectedPaymentMethod === "CASH" && hasTendered ? tenderedVal : finalPayableTotal,
        changeAmount: cashChange,
        paymentReference: payload.paymentReference,
        roomNumber: roomNumber.trim(),
        guestName: guestName.trim(),
        splitPaymentDetails: splitDetails,
        splitCashAmount:
          selectedPaymentMethod === "SPLIT" && splitCashNum > 0 ? splitCashNum : undefined,
        splitDigitalAmount:
          selectedPaymentMethod === "SPLIT" && splitDigitalNum > 0 ? splitDigitalNum : undefined,
        splitCreditRemainder: selectedPaymentMethod === "SPLIT" ? splitCreditRemainder : undefined,
        customerName: payload.customerName,
        customerPanNumber: payload.customerPanNumber,
        orderType:
          orderMode === "takeaway" ? "TAKEAWAY" : orderMode === "delivery" ? "DELIVERY" : "DINE_IN",
        tokenNumber: tokenNumber.trim() || undefined,
        deliveryPartner: orderMode === "delivery" ? deliveryPartner : undefined,
        deliveryAddress: orderMode === "delivery" ? deliveryAddress.trim() || undefined : undefined,
        customerPhone: customerPhone.trim() || undefined,
        deliveryCharge: effectiveDeliveryCharge,
        orderedLinesSnapshot: [...orderLines],
      });

      setIsPaymentOpen(false);
      setIsReceiptDialogOpen(true);

      const settledKey = getCartKey(selectedTable, orderMode);
      setTableCarts((prev) => {
        const updated = { ...prev };
        delete updated[settledKey];
        tableCartsRef.current = updated;
        if (selectedCompany?.id) {
          try {
            localStorage.setItem(
              `pos_restaurant_table_carts_${selectedCompany.id}`,
              JSON.stringify(updated),
            );
          } catch {}
        }
        return updated;
      });

      setOrderLines([]);
      setCurrentBill(null);
      setSelectedTable(null);
      selectedTableRef.current = null;
      setIdempotencyKey(null);
      setTokenNumber("");
      setCustomerPhone("");
      setDeliveryAddress("");
      setDeliveryCharge(0);
      await loadTables();
    } catch (error) {
      const errObj = error as {
        data?: { message?: string; code?: string; fieldErrors?: Record<string, string> };
        message?: string;
      };
      const msg =
        errObj?.data?.message ||
        errObj?.message ||
        "Checkout failed. Please check your session and payment details.";
      toast.error(msg, { duration: 6000 });
    } finally {
      setCheckingOut(false);
    }
  };

  if (!capabilities.orderTypes || !capabilities.serviceSelection) {
    return (
      <div className="container mx-auto p-6">
        <Card>
          <CardHeader>
            <CardTitle>Restaurant POS not available</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-muted-foreground">
              This company is not configured for restaurant operations.
            </p>
          </CardContent>
        </Card>
      </div>
    );
  }

  const totalCartItems = orderLines.reduce((acc, l) => acc + l.qty, 0);

  return (
    <div
      className={cn(
        "dark flex flex-col overflow-x-hidden bg-slate-950 text-slate-100 transition-all duration-150 selection:bg-blue-600 selection:text-white",
        isFullscreen
          ? "fixed inset-0 z-50 h-screen w-screen overflow-hidden"
          : "h-[calc(100dvh-3.5rem)] sm:h-[calc(100dvh-4rem)] overflow-hidden",
      )}
    >
      {/* Mobile Single-Row Compact Toolbar (< md) */}
      <div className="flex shrink-0 items-center justify-between gap-2 border-b border-slate-800 bg-slate-900 px-3 py-2 md:hidden">
        <div className="flex min-w-0 items-center gap-2">
          {activeTab === "kds" ? (
            <button
              type="button"
              onClick={() => setActiveTab("floor")}
              className="flex h-8 shrink-0 items-center gap-1.5 rounded-md border border-slate-700 bg-slate-800 px-2.5 text-xs font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
            >
              <ArrowLeft className="h-3.5 w-3.5" />
              <span>Back</span>
            </button>
          ) : mobileSection === "cart" ? (
            <button
              type="button"
              onClick={() => setMobileSection("menu")}
              className="flex h-8 shrink-0 items-center gap-1.5 rounded-md border border-slate-700 bg-slate-800 px-2.5 text-xs font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
            >
              <ArrowLeft className="h-3.5 w-3.5" />
              <span>Menu</span>
            </button>
          ) : settings.tableManagement ? (
            <button
              type="button"
              onClick={() => {
                setActiveTab("floor");
                setMobileSection(mobileSection === "tables" ? "menu" : "tables");
              }}
              className={cn(
                "flex h-8 shrink-0 items-center gap-1.5 rounded-md px-2.5 text-xs font-medium transition-colors",
                mobileSection === "tables"
                  ? "bg-blue-600 text-white"
                  : "border border-slate-700 bg-slate-800 text-slate-200 hover:bg-slate-700 hover:text-white",
              )}
            >
              <LayoutGrid className="h-3.5 w-3.5" />
              <span>Floor View</span>
            </button>
          ) : (
            <Link
              href="/pos/registers"
              onClick={handleBackOffice}
              className="flex h-8 shrink-0 items-center gap-1.5 rounded-md border border-slate-700 bg-slate-800 px-2.5 text-xs font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
            >
              <ArrowLeft className="h-3.5 w-3.5" />
              <span>Back</span>
            </Link>
          )}
        </div>

        <div className="flex shrink-0 items-center gap-1.5">
          {session ? (
            <button
              type="button"
              onClick={() => setIsCloseSessionOpen(true)}
              className="flex h-8 cursor-pointer items-center gap-1.5 rounded-full border border-emerald-500/40 bg-emerald-950/40 px-2.5 text-xs font-medium whitespace-nowrap text-emerald-400 hover:border-emerald-400 hover:bg-emerald-900/50"
            >
              <span className="flex h-2 w-2 rounded-full bg-emerald-400" />
              <span>Shift #{session.id}</span>
            </button>
          ) : (
            <Button
              size="sm"
              variant="outline"
              onClick={() => setIsSessionModalOpen(true)}
              className="h-8 border-amber-500/60 bg-amber-500/10 px-2.5 text-xs font-medium whitespace-nowrap text-amber-300 hover:bg-amber-500/20"
            >
              <DoorOpen className="mr-1 h-3.5 w-3.5 text-amber-400" />
              Open Shift
            </Button>
          )}

          <DropdownMenu modal>
            <DropdownMenuTrigger asChild>
              <Button
                type="button"
                size="icon"
                variant="outline"
                aria-label="More POS actions"
                className="size-8 shrink-0 border-slate-700 bg-slate-800 text-slate-200 hover:bg-slate-700 hover:text-white"
              >
                <MoreVertical className="size-4" />
              </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-52 bg-slate-900 text-slate-100 border-slate-800">
              <DropdownMenuItem asChild className="focus:bg-slate-800 focus:text-white">
                <Link href="/pos/registers" onClick={handleBackOffice}>
                  <ArrowLeft className="mr-2 size-4 text-slate-400" />
                  Back Office
                </Link>
              </DropdownMenuItem>
              <DropdownMenuItem
                onClick={() => {
                  setActiveTab("menu");
                  setMobileSection("menu");
                }}
                className="focus:bg-slate-800 focus:text-white"
              >
                <Store className="mr-2 size-4 text-slate-400" />
                Menu &amp; Categories
              </DropdownMenuItem>
              {settings.kds && (
                <DropdownMenuItem
                  onClick={() => setActiveTab("kds")}
                  className="focus:bg-slate-800 focus:text-white"
                >
                  <ChefHat className="mr-2 size-4 text-slate-400" />
                  Kitchen Display (KDS)
                </DropdownMenuItem>
              )}
              <DropdownMenuItem
                onClick={toggleFullscreen}
                className="focus:bg-slate-800 focus:text-white"
              >
                {isFullscreen ? (
                  <>
                    <Minimize2 className="mr-2 size-4 text-blue-400" />
                    Exit Fullscreen
                  </>
                ) : (
                  <>
                    <Maximize2 className="mr-2 size-4 text-amber-400" />
                    Fullscreen
                  </>
                )}
              </DropdownMenuItem>
              <DropdownMenuSeparator className="bg-slate-800" />
              <DropdownMenuItem
                onClick={handleOpenAddTable}
                className="focus:bg-slate-800 focus:text-white"
              >
                <Plus className="mr-2 size-4 text-blue-400" />
                Add Table / Order
              </DropdownMenuItem>
              {tables.length === 0 && (
                <DropdownMenuItem
                  onClick={handleBootstrapTables}
                  className="focus:bg-slate-800 focus:text-white"
                >
                  <Sparkles className="mr-2 size-4 text-amber-400" />
                  Bootstrap Tables
                </DropdownMenuItem>
              )}
            </DropdownMenuContent>
          </DropdownMenu>
        </div>
      </div>

      {/* Desktop Top Navbar (>= md) */}
      <div className="hidden shrink-0 items-center justify-between gap-2 border-b border-slate-800 bg-slate-900 px-3 py-2 md:flex sm:px-4">
        <div className="flex min-w-0 scrollbar-none items-center gap-1.5 overflow-x-auto sm:gap-2">
          <Link
            href="/pos/registers"
            onClick={handleBackOffice}
            className="flex shrink-0 items-center gap-1.5 rounded-md border border-slate-700 px-2.5 py-1.5 text-xs font-semibold text-slate-300 transition-colors hover:bg-slate-800 hover:text-white"
            title="Return to ERP Back-Office"
          >
            <ArrowLeft className="h-3.5 w-3.5 text-slate-300" />
            <span className="inline">Back Office</span>
          </Link>
          {settings.tableManagement && (
            <button
              onClick={() => {
                setActiveTab("floor");
                setMobileSection("tables");
              }}
              className={`flex shrink-0 items-center gap-1.5 rounded-md px-2.5 py-1.5 text-xs font-medium transition-colors sm:px-3 sm:text-sm ${
                activeTab === "floor"
                  ? "bg-blue-600 text-white"
                  : "text-slate-400 hover:bg-slate-800"
              }`}
            >
              <LayoutGrid className="h-4 w-4" />
              <span>Floor View</span>
            </button>
          )}
          <button
            onClick={() => {
              setActiveTab("menu");
              setMobileSection("menu");
            }}
            className={`flex shrink-0 items-center gap-1.5 rounded-md px-2.5 py-1.5 text-xs font-medium transition-colors sm:px-3 sm:text-sm ${
              activeTab === "menu" ? "bg-blue-600 text-white" : "text-slate-400 hover:bg-slate-800"
            }`}
          >
            <Store className="h-4 w-4" />
            <span>Menu & Counter</span>
          </button>
          {settings.kds && (
            <button
              onClick={() => setActiveTab("kds")}
              className={`flex shrink-0 items-center gap-1.5 rounded-md px-2.5 py-1.5 text-xs font-medium transition-colors sm:px-3 sm:text-sm ${
                activeTab === "kds" ? "bg-blue-600 text-white" : "text-slate-400 hover:bg-slate-800"
              }`}
            >
              <ChefHat className="h-4 w-4" />
              <span className="hidden sm:inline">Kitchen Display</span> (KDS)
            </button>
          )}
        </div>
        <div className="flex shrink-0 items-center gap-1.5 sm:gap-2">
          {/* Fullscreen Kiosk Mode Button */}
          <Button
            size="sm"
            variant="outline"
            onClick={toggleFullscreen}
            className="h-8 gap-1.5 border border-slate-700 bg-slate-800 px-2.5 text-xs font-medium text-slate-200 shadow-xs hover:bg-slate-700 hover:text-white"
            title="Toggle Fullscreen Kiosk Mode (F11 or Alt+F)"
          >
            {isFullscreen ? (
              <>
                <Minimize2 className="h-3.5 w-3.5 text-blue-400" />
                <span className="hidden sm:inline">Exit Fullscreen</span>
                <span className="hidden font-mono text-[10px] text-slate-400 md:inline">(F11)</span>
              </>
            ) : (
              <>
                <Maximize2 className="h-3.5 w-3.5 text-amber-400" />
                <span className="hidden sm:inline">Full Screen</span>
                <span className="hidden font-mono text-[10px] text-slate-400 md:inline">(F11)</span>
              </>
            )}
          </Button>

          {/* POS Session Status Indicator */}
          {session ? (
            <button
              type="button"
              onClick={() => setIsCloseSessionOpen(true)}
              className="flex cursor-pointer items-center gap-1.5 rounded-full border border-emerald-500/40 bg-emerald-950/40 px-2.5 py-1 text-xs font-medium text-emerald-400 transition-colors hover:border-emerald-400 hover:bg-emerald-900/50"
              title={`Register #${session.registerId} - Shift #${session.id}. Click to close shift and count cash drawer.`}
            >
              <span className="flex h-2 w-2 rounded-full bg-emerald-400" />
              <span>Shift #{session.id}</span>
              <span className="ml-0.5 border-l border-emerald-500/30 pl-1.5 text-[10px] text-emerald-300/80">
                End Shift
              </span>
            </button>
          ) : (
            <Button
              size="sm"
              variant="outline"
              onClick={() => setIsSessionModalOpen(true)}
              className="h-7 border-amber-500/60 bg-amber-500/10 text-xs font-medium text-amber-300 hover:bg-amber-500/20"
            >
              <DoorOpen className="mr-1 h-3.5 w-3.5 text-amber-400" />
              Open Shift
            </Button>
          )}

          <div className="hidden items-center gap-1.5 rounded-full border border-slate-700 bg-slate-900 px-2.5 py-1 text-xs font-medium md:flex">
            {isOnline ? (
              <span className="flex h-2 w-2 animate-pulse rounded-full bg-emerald-400" />
            ) : (
              <span className="flex h-2 w-2 rounded-full bg-amber-400" />
            )}
            <span className={isOnline ? "text-emerald-400" : "text-amber-400"}>
              {isOnline ? "Online" : "Offline"}
            </span>
          </div>
          {tables.length === 0 && (
            <Button
              size="sm"
              variant="outline"
              onClick={handleBootstrapTables}
              className="h-8 border border-slate-700 bg-slate-800 text-xs font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
            >
              <Sparkles className="mr-1.5 h-3.5 w-3.5 text-amber-400" />
              <span className="hidden sm:inline">Bootstrap Tables</span>
            </Button>
          )}
          <Button
            size="sm"
            variant="default"
            onClick={handleOpenAddTable}
            className="h-8 bg-blue-600 text-xs font-medium text-white shadow-xs hover:bg-blue-700"
          >
            <Plus className="mr-1 h-3.5 w-3.5" />
            <span className="hidden sm:inline">Add Table</span>
          </Button>
        </div>
      </div>

      {/* Mobile Segmented Navigation Tab Bar */}
      {(activeTab === "floor" || activeTab === "menu") && (
        <div
          className={cn(
            "z-10 grid shrink-0 gap-1.5 border-b border-slate-800 bg-slate-900/95 px-3 py-1.5 lg:hidden",
            settings.tableManagement && activeTab === "floor" ? "grid-cols-3" : "grid-cols-2",
          )}
        >
          {settings.tableManagement && activeTab === "floor" && (
            <button
              type="button"
              onClick={() => setMobileSection("tables")}
              className={cn(
                "flex h-9 min-w-0 items-center justify-center gap-1 rounded-lg px-2 text-xs font-medium whitespace-nowrap transition-all",
                mobileSection === "tables"
                  ? "bg-blue-600 text-white shadow-xs"
                  : "text-slate-400 hover:bg-slate-800/80 hover:text-slate-200",
              )}
            >
              <LayoutGrid className="h-3.5 w-3.5 shrink-0" />
              <span className="truncate">
                {selectedTable ? selectedTable.tableNumber : "Tables"}
              </span>
            </button>
          )}
          <button
            type="button"
            onClick={() => setMobileSection("menu")}
            className={cn(
              "flex h-9 min-w-0 items-center justify-center gap-1 rounded-lg px-2 text-xs font-medium whitespace-nowrap transition-all",
              mobileSection === "menu"
                ? "bg-blue-600 text-white shadow-xs"
                : "text-slate-400 hover:bg-slate-800/80 hover:text-slate-200",
            )}
          >
            <Store className="h-3.5 w-3.5 shrink-0" />
            <span>Menu</span>
          </button>
          <button
            type="button"
            onClick={() => setMobileSection("cart")}
            className={cn(
              "flex h-9 min-w-0 items-center justify-center gap-1 rounded-lg px-2 text-xs font-medium whitespace-nowrap transition-all",
              mobileSection === "cart"
                ? "bg-blue-600 text-white shadow-xs"
                : "text-slate-400 hover:bg-slate-800/80 hover:text-slate-200",
            )}
          >
            <ShoppingCart className="h-3.5 w-3.5 shrink-0" />
            <span>
              Cart{totalCartItems > 0 ? ` (${totalCartItems})` : ""}
            </span>
          </button>
        </div>
      )}

      {(activeTab === "floor" || activeTab === "menu") && (
        <div className="flex min-h-0 flex-1 flex-col overflow-hidden lg:flex-row">
          {/* Left: Floor & Tables */}
          {settings.tableManagement && activeTab === "floor" && (
            <>
              {/* Collapsed Table Strip (Desktop/Laptop) */}
              {isTablesCollapsed && (
                <div className="hidden w-12 shrink-0 flex-col items-center justify-between border-r border-slate-800 bg-slate-900 px-1.5 py-3 lg:flex">
                  <div className="flex flex-col items-center gap-3">
                    <Button
                      size="icon"
                      variant="ghost"
                      onClick={() => setIsTablesCollapsed(false)}
                      className="h-8 w-8 text-slate-400 hover:bg-slate-800 hover:text-white"
                      title="Expand Floor Tables (Alt+T)"
                    >
                      <ChevronRight className="h-4 w-4 text-blue-400" />
                    </Button>
                    <div className="mt-6 origin-center rotate-90 text-[11px] font-semibold tracking-wider whitespace-nowrap text-slate-400 uppercase">
                      Tables
                    </div>
                  </div>
                  {selectedTable && (
                    <div
                      onClick={() => setIsTablesCollapsed(false)}
                      className="cursor-pointer rounded border border-blue-500/40 bg-blue-950/40 p-1 text-center"
                      title={`Active Table: ${selectedTable.tableNumber}`}
                    >
                      <span className="font-mono text-[10px] font-bold text-blue-400">
                        {selectedTable.tableNumber}
                      </span>
                    </div>
                  )}
                </div>
              )}

              {/* Full / Expanded Tables Sidebar */}
              <aside
                className={cn(
                  "w-full shrink-0 overflow-y-auto border-b border-slate-800 bg-slate-900 p-3 lg:w-60 lg:border-r lg:border-b-0 lg:p-4 xl:w-72",
                  isTablesCollapsed && "lg:hidden",
                  mobileSection !== "tables" && "hidden lg:block",
                )}
              >
                <div className="mb-3 flex items-center justify-between gap-1.5">
                  <div className="flex min-w-0 items-center gap-1.5">
                    <h2 className="truncate text-xs font-semibold tracking-wide text-slate-400 uppercase sm:text-sm">
                      Floor
                    </h2>
                    <Button
                      size="icon"
                      variant="ghost"
                      onClick={() => setIsTablesCollapsed(true)}
                      className="hidden h-6 w-6 text-slate-400 hover:bg-slate-800 hover:text-white lg:flex"
                      title="Collapse Tables Panel (Alt+T)"
                    >
                      <ChevronLeft className="h-3.5 w-3.5" />
                    </Button>
                  </div>
                  <Select value={floor} onValueChange={setFloor}>
                    <SelectTrigger className="h-7 w-28 border-slate-700 bg-slate-800 text-xs text-slate-100 sm:h-8 sm:w-32">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      {floors.map((f) => (
                        <SelectItem key={f} value={f}>
                          {f === "all" ? "All Floors" : f}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>

                {loadingTables ? (
                  <p className="text-sm text-slate-400">Loading tables…</p>
                ) : (
                  <div className="grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-2">
                    {filteredTables.map((t) => {
                      const cartKey = `table_${t.id}`;
                      const cartInfo = tableCarts[cartKey];
                      const activeItemCount =
                        cartInfo?.orderLines?.reduce((sum, l) => sum + l.qty, 0) || 0;
                      const activeTotal =
                        cartInfo?.orderLines?.reduce(
                          (sum, l) => sum + (l.price + (l.modifierPrice || 0)) * l.qty,
                          0,
                        ) || 0;
                      const hasActiveDraft = activeItemCount > 0;

                      return (
                        <button
                          key={t.id}
                          onClick={() => handleSelectTable(t)}
                          className={`relative rounded-lg border p-2 text-left transition-all sm:p-2.5 ${statusColor(t.status)} ${
                            selectedTable?.id === t.id
                              ? "shadow-md ring-2 ring-blue-400 ring-offset-1 ring-offset-slate-950"
                              : ""
                          }`}
                        >
                          <div className="flex items-center justify-between">
                            <span className="text-xs font-bold sm:text-sm">{t.tableNumber}</span>
                            <div className="flex items-center gap-1">
                              {hasActiveDraft && (
                                <span className="flex items-center gap-0.5 rounded-full border border-emerald-500/40 bg-emerald-500/25 px-1.5 py-0.5 text-[9px] font-bold text-emerald-300">
                                  <ShoppingCart className="h-2.5 w-2.5" />
                                  {activeItemCount}
                                </span>
                              )}
                              <span className="text-[10px] opacity-75">{t.capacity}P</span>
                            </div>
                          </div>
                          <div className="mt-1 flex items-center justify-between text-xs font-medium">
                            <span className="max-w-[65px] truncate text-[11px]">
                              {statusLabel(t.status)}
                            </span>
                            {hasActiveDraft ? (
                              <span className="truncate font-mono text-[10px] font-semibold text-emerald-300">
                                Rs. {activeTotal.toFixed(0)}
                              </span>
                            ) : (
                              t.section && (
                                <span className="max-w-[55px] truncate text-[10px] opacity-60">
                                  {t.section}
                                </span>
                              )
                            )}
                          </div>
                        </button>
                      );
                    })}
                    {filteredTables.length === 0 && (
                      <div className="col-span-full py-6 text-center">
                        <p className="text-sm text-slate-400">No tables configured.</p>
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={handleBootstrapTables}
                          className="mt-3 border border-slate-700 bg-slate-800 text-xs font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
                        >
                          <Sparkles className="mr-1.5 h-3.5 w-3.5 text-amber-400" />
                          Seed Default Tables
                        </Button>
                      </div>
                    )}
                  </div>
                )}

                {/* Selected Table Actions Card */}
                {selectedTable && (
                  <div className="mt-4 rounded-lg border border-slate-700 bg-slate-800/90 p-2.5 text-xs shadow-md sm:p-3">
                    <div className="flex items-center justify-between">
                      <span className="text-sm font-bold text-slate-100">
                        {selectedTable.tableNumber}
                      </span>
                      <div className="flex items-center gap-1">
                        <Button
                          size="icon"
                          variant="ghost"
                          className="h-6 w-6 text-slate-400 hover:text-slate-100"
                          onClick={() => handleOpenEditTable(selectedTable)}
                        >
                          <Edit className="h-3 w-3" />
                        </Button>
                        {selectedTable.status === "FREE" && (
                          <Button
                            size="icon"
                            variant="ghost"
                            className="h-6 w-6 text-slate-400 hover:text-red-400"
                            onClick={() => handleDeleteTable(selectedTable.id)}
                          >
                            <Trash2 className="h-3 w-3" />
                          </Button>
                        )}
                      </div>
                    </div>
                    <div className="mt-1 grid grid-cols-2 gap-1 text-[11px] text-slate-400">
                      <p>
                        Status:{" "}
                        <span className="font-semibold text-slate-200">
                          {statusLabel(selectedTable.status)}
                        </span>
                      </p>
                      <p>
                        Capacity:{" "}
                        <span className="font-semibold text-slate-200">
                          {selectedTable.capacity} Seats
                        </span>
                      </p>
                      <p className="col-span-2">
                        Section:{" "}
                        <span className="font-semibold text-slate-200">
                          {selectedTable.section || "Main Floor"}
                        </span>
                      </p>
                    </div>

                    <div className="mt-3 flex flex-wrap gap-1 border-t border-slate-700 pt-2">
                      {selectedTable.status === "FREE" && (
                        <Button
                          size="sm"
                          className="h-7 bg-emerald-600 px-2 text-xs font-medium text-white hover:bg-emerald-700"
                          onClick={handleOccupy}
                        >
                          Occupy
                        </Button>
                      )}
                      {(selectedTable.status === "OCCUPIED" ||
                        selectedTable.status === "ORDERED" ||
                        selectedTable.status === "BILLING") && (
                        <>
                          {selectedTable.status === "OCCUPIED" && (
                            <Button
                              size="sm"
                              variant="outline"
                              className="h-7 border border-violet-500/60 bg-violet-950/40 px-2 text-xs font-medium text-violet-200 hover:bg-violet-900/60 hover:text-white"
                              onClick={handleMarkOrdered}
                            >
                              Mark Ordered
                            </Button>
                          )}
                          <Button
                            size="sm"
                            variant="outline"
                            className="h-7 border border-blue-500/60 bg-blue-950/40 px-2 text-xs font-medium text-blue-200 hover:bg-blue-900/60 hover:text-white"
                            onClick={() => setIsTransferOpen(true)}
                          >
                            <ArrowRightLeft className="mr-1 h-3 w-3" />
                            Shift
                          </Button>
                          <Button
                            size="sm"
                            variant="outline"
                            className="h-7 border border-purple-500/60 bg-purple-950/40 px-2 text-xs font-medium text-purple-200 hover:bg-purple-900/60 hover:text-white"
                            onClick={() => setIsMergeOpen(true)}
                          >
                            <Merge className="mr-1 h-3 w-3" />
                            Merge
                          </Button>
                          <Button
                            size="sm"
                            variant="outline"
                            className="h-7 border border-amber-500/60 bg-amber-950/40 px-2 text-xs font-medium text-amber-200 hover:bg-amber-900/60 hover:text-white"
                            onClick={handleMarkCleaning}
                          >
                            Cleaning
                          </Button>
                          <Button
                            size="sm"
                            variant="ghost"
                            className="h-7 border border-red-500/40 bg-red-950/20 px-2 text-xs font-medium text-red-300 hover:bg-red-900/40 hover:text-red-100"
                            onClick={handleFree}
                          >
                            Free
                          </Button>
                        </>
                      )}
                      {selectedTable.status === "CLEANING" && (
                        <Button
                          size="sm"
                          className="h-7 bg-emerald-600 px-2 text-xs font-medium text-white hover:bg-emerald-700"
                          onClick={handleFree}
                        >
                          Mark Available
                        </Button>
                      )}
                    </div>
                  </div>
                )}
              </aside>
            </>
          )}

          {/* Center: Menu Catalogue */}
          <main
            className={cn(
              "min-w-0 flex-1 overflow-y-auto p-3 sm:p-4",
              mobileSection !== "menu" && "hidden lg:block",
            )}
          >
            <div className="mb-3 flex items-center gap-2">
              <div className="relative flex-1">
                <Search className="absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400" />
                <Input
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder="Search food, beverages & bar items…"
                  className="h-8 border-slate-700 bg-slate-800 pl-9 text-xs text-slate-100 sm:h-9 sm:text-sm"
                />
              </div>
            </div>

            {/* Category Filter Pills */}
            {categories.length > 1 && (
              <div className="mb-3 flex scrollbar-none items-center gap-1.5 overflow-x-auto pb-1 sm:mb-4">
                {categories.map((cat) => (
                  <button
                    key={cat}
                    onClick={() => setSelectedCategory(cat)}
                    className={`shrink-0 rounded-full px-2.5 py-1 text-xs font-medium transition-colors sm:px-3 ${
                      selectedCategory === cat
                        ? "bg-blue-600 font-semibold text-white shadow-sm"
                        : "border border-slate-700 bg-slate-800 text-slate-400 hover:bg-slate-700 hover:text-slate-200"
                    }`}
                  >
                    {cat}
                  </button>
                ))}
              </div>
            )}

            <div
              className={cn(
                "grid gap-2 sm:gap-2.5",
                isTablesCollapsed || activeTab === "menu"
                  ? "grid-cols-2 sm:grid-cols-3 md:grid-cols-3 lg:grid-cols-3 xl:grid-cols-4 2xl:grid-cols-5"
                  : "grid-cols-2 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-2 xl:grid-cols-3 2xl:grid-cols-4",
              )}
            >
              {filteredItems.map((q) => (
                <button
                  key={q.id}
                  onClick={() =>
                    addToOrder({
                      itemId: q.itemId,
                      itemName: q.itemName,
                      itemCode: q.itemCode,
                      defaultPrice: q.defaultPrice,
                      taxabilityType: q.taxabilityType,
                      vatRate: q.vatRate,
                      defaultCourse: q.defaultCourse,
                    })
                  }
                  className="group flex min-h-[96px] flex-col justify-between rounded-lg border border-slate-700 bg-slate-800/80 p-2.5 text-left shadow-xs transition-all hover:border-blue-500 hover:bg-slate-800 active:scale-[0.98] sm:p-3"
                >
                  <div className="w-full">
                    <div className="flex items-start justify-between gap-1">
                      <span
                        className="line-clamp-2 text-xs leading-snug font-semibold group-hover:text-blue-300 sm:text-sm"
                        title={q.itemName}
                      >
                        {q.itemName}
                      </span>
                      <div className="flex shrink-0 items-center gap-1">
                        {q.isQuickItem && (
                          <span
                            className="shrink-0 text-[10px] font-semibold text-amber-400"
                            title="Quick Pick"
                          >
                            ★
                          </span>
                        )}
                      </div>
                    </div>
                    <div className="mt-1 flex items-center gap-1.5 text-[11px] text-slate-400">
                      {q.uomCode && (
                        <span className="font-mono text-[10px] uppercase opacity-75">
                          {q.uomCode}
                        </span>
                      )}
                      {q.category && q.category !== "Quick Picks" && (
                        <span className="max-w-[100px] truncate text-[10px] text-slate-400 opacity-75">
                          • {q.category}
                        </span>
                      )}
                    </div>
                  </div>
                  <div className="mt-2 font-mono text-xs font-bold text-emerald-400 sm:text-sm">
                    {q.defaultPrice != null && q.defaultPrice > 0
                      ? `Rs. ${q.defaultPrice.toFixed(2)}`
                      : "Rs. (catalog)"}
                  </div>
                </button>
              ))}
              {filteredItems.length === 0 && (
                <p className="col-span-full py-8 text-center text-sm text-slate-400">
                  No items match your search.
                </p>
              )}
            </div>

            {/* Active KOT Orders Display */}
            {selectedTable && kitchenOrders.length > 0 && (
              <div className="mt-6 border-t border-slate-800 pt-4">
                <div className="mb-2 flex items-center justify-between">
                  <h3 className="text-sm font-semibold text-slate-300">
                    Kitchen Orders for Table {selectedTable.tableNumber}
                  </h3>
                  <Badge variant="outline">{kitchenOrders.length} KOT(s)</Badge>
                </div>
                <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
                  {kitchenOrders.map((ko) => (
                    <div
                      key={ko.id}
                      className="rounded-md border border-slate-700 bg-slate-800/60 p-2.5 text-xs"
                    >
                      <div className="flex items-center justify-between">
                        <span className="font-semibold text-slate-200">
                          {ko.kotNumber || `KOT #${ko.id}`}
                        </span>
                        <div className="flex items-center gap-1.5">
                          <Button
                            size="icon"
                            variant="ghost"
                            className="h-5 w-5 text-slate-400 hover:text-slate-100"
                            onClick={() => handleViewTicket(ko.id)}
                            title="Print KOT Slip"
                          >
                            <Printer className="h-3 w-3" />
                          </Button>
                          <Badge
                            variant="outline"
                            className={
                              ko.status === "SERVED"
                                ? "border-emerald-500/30 text-emerald-400"
                                : ko.status === "READY"
                                  ? "border-blue-500/30 text-blue-400"
                                  : "border-amber-500/30 text-amber-400"
                            }
                          >
                            {ko.status}
                          </Badge>
                        </div>
                      </div>
                      <p className="mt-1 text-[11px] text-slate-400">
                        Waiter: {ko.waiter || "—"} · Course {ko.course}
                      </p>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </main>

          {/* Right: Current Order / Live Table Bill */}
          <aside
            className={cn(
              "flex h-full min-h-0 w-full shrink-0 flex-col overflow-hidden overflow-x-hidden border-t border-slate-800 bg-slate-900 lg:w-[380px] lg:border-t-0 lg:border-l xl:w-[420px] 2xl:w-[460px]",
              mobileSection !== "cart" && "hidden lg:flex",
            )}
          >
            {/* Cart Header */}
            <div className="flex shrink-0 items-center justify-between border-b border-slate-800 bg-slate-900/95 px-3 py-2 sm:p-3.5">
              <div className="flex min-w-0 items-center gap-2">
                {/* Mobile Back Button to Menu */}
                <button
                  type="button"
                  onClick={() => setMobileSection("menu")}
                  className="mr-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-md text-slate-400 hover:bg-slate-800 hover:text-white lg:hidden"
                  title="Back to Menu Catalogue"
                >
                  <ArrowLeft className="h-4 w-4" />
                </button>
                <div className="flex min-w-0 items-center gap-2">
                  <div className="flex h-7 w-7 shrink-0 items-center justify-center rounded-md border border-blue-500/20 bg-blue-500/10 text-blue-400">
                    <ShoppingCart className="h-3.5 w-3.5" />
                  </div>
                  <div className="min-w-0">
                    <h2 className="truncate text-xs font-bold tracking-wider text-slate-200 uppercase sm:text-sm">
                      {selectedTable
                        ? `Table ${selectedTable.tableNumber}`
                        : orderMode === "takeaway"
                          ? "Takeaway Order"
                          : orderMode === "delivery"
                            ? "Delivery Order"
                            : "Order Cart"}
                    </h2>
                    {selectedTable && (
                      <span
                        className={cn(
                          "block truncate text-[10px] font-medium",
                          selectedTable.status === "FREE" ? "text-slate-400" : "text-amber-400",
                        )}
                      >
                        {statusLabel(selectedTable.status)} · {selectedTable.capacity} Seats
                      </span>
                    )}
                  </div>
                </div>
              </div>
              <div className="flex shrink-0 items-center gap-1">
                {orderLines.length > 0 && (
                  <Button
                    size="sm"
                    variant="ghost"
                    className="h-7 px-2 text-xs text-slate-400 hover:bg-red-950/20 hover:text-red-400"
                    onClick={handleClearCurrentCart}
                    title="Clear Cart"
                  >
                    Clear
                  </Button>
                )}
                {selectedTable && (
                  <Button
                    size="icon"
                    variant="ghost"
                    className="h-7 w-7 text-slate-400 hover:bg-slate-800 hover:text-slate-100"
                    onClick={() => loadCurrentBill(selectedTable.id)}
                    title="Refresh Table Bill"
                  >
                    <RefreshCw className={`h-3.5 w-3.5 ${loadingBill ? "animate-spin" : ""}`} />
                  </Button>
                )}
              </div>
            </div>

            {/* Mobile Collapsible Order Mode & Table Meta Strip (< md) */}
            <div className="shrink-0 space-y-2 border-b border-slate-800/80 bg-slate-900/60 px-3 py-2 md:hidden">
              <div className="flex items-center justify-between gap-2">
                <div className="flex min-w-0 flex-1 items-center gap-1 rounded-md border border-slate-800 bg-slate-950 p-0.5">
                  {settings.dineIn !== false && (
                    <button
                      type="button"
                      onClick={() => handleSwitchOrderMode("dine-in")}
                      className={cn(
                        "flex flex-1 items-center justify-center gap-1 rounded px-1.5 py-1 text-[11px] font-semibold whitespace-nowrap transition-all",
                        orderMode === "dine-in"
                          ? "bg-blue-600 text-white"
                          : "text-slate-400 hover:text-slate-200",
                      )}
                    >
                      <UtensilsCrossed className="h-3 w-3 shrink-0" />
                      <span>Dine-in</span>
                    </button>
                  )}
                  {settings.takeaway !== false && (
                    <button
                      type="button"
                      onClick={() => handleSwitchOrderMode("takeaway")}
                      className={cn(
                        "flex flex-1 items-center justify-center gap-1 rounded px-1.5 py-1 text-[11px] font-semibold whitespace-nowrap transition-all",
                        orderMode === "takeaway"
                          ? "bg-blue-600 text-white"
                          : "text-slate-400 hover:text-slate-200",
                      )}
                    >
                      <ShoppingBag className="h-3 w-3 shrink-0" />
                      <span>Takeaway</span>
                    </button>
                  )}
                  {settings.delivery === true && (
                    <button
                      type="button"
                      onClick={() => handleSwitchOrderMode("delivery")}
                      className={cn(
                        "flex flex-1 items-center justify-center gap-1 rounded px-1.5 py-1 text-[11px] font-semibold whitespace-nowrap transition-all",
                        orderMode === "delivery"
                          ? "bg-blue-600 text-white"
                          : "text-slate-400 hover:text-slate-200",
                      )}
                    >
                      <Bike className="h-3 w-3 shrink-0" />
                      <span>Delivery</span>
                    </button>
                  )}
                </div>
              </div>

              <button
                type="button"
                onClick={() => setMobileMetaExpanded((prev) => !prev)}
                className="flex w-full items-center justify-between gap-2 rounded-md border border-slate-800 bg-slate-800/70 px-2.5 py-1.5 text-left text-xs text-slate-200"
              >
                <span className="min-w-0 truncate font-medium">
                  {orderMode === "dine-in"
                    ? selectedTable
                      ? `Table ${selectedTable.tableNumber} · ${guestCount} guests · ${statusLabel(selectedTable.status)}`
                      : "No table selected"
                    : orderMode === "takeaway"
                      ? `Takeaway${tokenNumber ? ` · #${tokenNumber}` : ""}`
                      : `Delivery · ${deliveryPartner}`}
                </span>
                <span className="flex shrink-0 items-center gap-1 text-[11px] font-medium text-blue-400">
                  <span>{mobileMetaExpanded ? "Hide" : "Edit details"}</span>
                  {mobileMetaExpanded ? (
                    <ChevronUp className="h-3.5 w-3.5" />
                  ) : (
                    <ChevronDown className="h-3.5 w-3.5" />
                  )}
                </span>
              </button>

              {mobileMetaExpanded && (
                <div className="max-h-44 space-y-2 overflow-y-auto pt-1">
                  {currentBill && currentBill.lines.length > 0 && (
                    <div className="rounded-md border border-amber-500/40 bg-amber-500/10 p-2 text-xs text-amber-200">
                      <div className="flex items-center justify-between font-semibold">
                        <span>Accumulated Bill ({currentBill.kotCount} KOT)</span>
                        <span>Rs. {currentBill.subtotal.toFixed(2)}</span>
                      </div>
                    </div>
                  )}

                  {orderMode === "dine-in" && selectedTable && (
                    <div className="space-y-2 rounded-md border border-slate-700 bg-slate-800/90 p-2 text-xs">
                      <div className="flex items-center gap-2">
                        <Users className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                        <Input
                          type="number"
                          min={1}
                          value={guestCount}
                          onChange={(e) => setGuestCount(Number(e.target.value) || 1)}
                          className="h-7 w-16 border-slate-700 bg-slate-900 font-mono text-slate-100"
                        />
                        <span className="text-slate-400">guests</span>
                      </div>
                      {settings.waiterAssignment && (
                        <Input
                          value={waiter}
                          onChange={(e) => setWaiter(e.target.value)}
                          placeholder="Waiter Name"
                          className="h-7 w-full border-slate-700 bg-slate-900 text-slate-100"
                        />
                      )}
                      {settings.orderNotes && (
                        <Input
                          value={orderNotes}
                          onChange={(e) => setOrderNotes(e.target.value)}
                          placeholder="Order / Kitchen notes"
                          className="h-7 w-full border-slate-700 bg-slate-900 text-slate-100"
                        />
                      )}
                    </div>
                  )}

                  {orderMode === "takeaway" && (
                    <div className="grid grid-cols-2 gap-2 rounded-md border border-slate-700 bg-slate-800/90 p-2 text-xs">
                      <Input
                        value={tokenNumber}
                        onChange={(e) => setTokenNumber(e.target.value)}
                        placeholder="Token # (e.g. TK-012)"
                        className="h-7 border-slate-700 bg-slate-900 font-mono text-xs text-slate-100"
                      />
                      <Input
                        value={customerPhone}
                        onChange={(e) => setCustomerPhone(e.target.value)}
                        placeholder="Phone (98...)"
                        className="h-7 border-slate-700 bg-slate-900 font-mono text-xs text-slate-100"
                      />
                    </div>
                  )}

                  {orderMode === "delivery" && (
                    <div className="space-y-2 rounded-md border border-slate-700 bg-slate-800/90 p-2 text-xs">
                      <div className="flex flex-wrap gap-1">
                        {["Pathao Food", "Foodmandu", "Bhojdeals", "In-House Rider", "Other"].map(
                          (partner) => (
                            <button
                              key={partner}
                              type="button"
                              onClick={() => setDeliveryPartner(partner)}
                              className={cn(
                                "rounded px-2 py-0.5 text-[10px] font-medium",
                                deliveryPartner === partner
                                  ? "bg-emerald-600 text-white"
                                  : "border border-slate-700 bg-slate-900 text-slate-400",
                              )}
                            >
                              {partner}
                            </button>
                          ),
                        )}
                      </div>
                      <div className="grid grid-cols-2 gap-2">
                        <Input
                          value={customerPhone}
                          onChange={(e) => setCustomerPhone(e.target.value)}
                          placeholder="Customer Phone"
                          className="h-7 border-slate-700 bg-slate-900 font-mono text-xs text-slate-100"
                        />
                        <Input
                          type="number"
                          min={0}
                          value={deliveryCharge || ""}
                          onChange={(e) => setDeliveryCharge(Number(e.target.value) || 0)}
                          placeholder="Delivery Fee"
                          className="h-7 border-slate-700 bg-slate-900 font-mono text-xs text-slate-100"
                        />
                      </div>
                      <Input
                        value={deliveryAddress}
                        onChange={(e) => setDeliveryAddress(e.target.value)}
                        placeholder="Drop Address / Landmark"
                        className="h-7 border-slate-700 bg-slate-900 text-xs text-slate-100"
                      />
                    </div>
                  )}
                </div>
              )}
            </div>

            {/* Desktop Upper Config / Mode Strip (>= md) */}
            <div className="hidden max-h-[30vh] shrink-0 space-y-2 overflow-y-auto border-b border-slate-800/80 bg-slate-900/60 px-3 py-2.5 md:block sm:px-4">
              {/* Order Mode Selector */}
              <div className="flex gap-1.5 rounded-lg border border-slate-800 bg-slate-950 p-1">
                {settings.dineIn !== false && (
                  <button
                    type="button"
                    onClick={() => handleSwitchOrderMode("dine-in")}
                    className={`flex flex-1 items-center justify-center gap-1 rounded-md px-2 py-1.5 text-xs font-semibold transition-all ${
                      orderMode === "dine-in"
                        ? "bg-blue-600 text-white shadow-xs"
                        : "text-slate-400 hover:bg-slate-800/80 hover:text-slate-200"
                    }`}
                  >
                    <UtensilsCrossed className="h-3.5 w-3.5" />
                    <span>Dine-in</span>
                  </button>
                )}
                {settings.takeaway !== false && (
                  <button
                    type="button"
                    onClick={() => handleSwitchOrderMode("takeaway")}
                    className={`flex flex-1 items-center justify-center gap-1 rounded-md px-2 py-1.5 text-xs font-semibold transition-all ${
                      orderMode === "takeaway"
                        ? "bg-blue-600 text-white shadow-xs"
                        : "text-slate-400 hover:bg-slate-800/80 hover:text-slate-200"
                    }`}
                  >
                    <ShoppingBag className="h-3.5 w-3.5" />
                    <span>Takeaway</span>
                  </button>
                )}
                {settings.delivery === true && (
                  <button
                    type="button"
                    onClick={() => handleSwitchOrderMode("delivery")}
                    className={`flex flex-1 items-center justify-center gap-1 rounded-md px-2 py-1.5 text-xs font-semibold transition-all ${
                      orderMode === "delivery"
                        ? "bg-blue-600 text-white shadow-xs"
                        : "text-slate-400 hover:bg-slate-800/80 hover:text-slate-200"
                    }`}
                  >
                    <Bike className="h-3.5 w-3.5" />
                    <span>Delivery</span>
                  </button>
                )}
              </div>

              {/* Takeaway Quick Counter Card */}
              {orderMode === "takeaway" && (
                <div className="space-y-2 rounded-lg border border-slate-700 bg-slate-800/90 p-2.5 text-xs">
                  <div className="flex items-center justify-between font-semibold text-slate-200">
                    <span className="flex items-center gap-1.5">
                      <ShoppingBag className="h-3.5 w-3.5 text-blue-400" />
                      Takeaway Counter Pickup
                    </span>
                    <Badge
                      variant="outline"
                      className="border-blue-500/40 bg-blue-500/10 text-[10px] text-blue-300"
                    >
                      Quick Token
                    </Badge>
                  </div>
                  <div className="grid grid-cols-2 gap-2">
                    <div className="space-y-1">
                      <Label className="text-[10px] text-slate-400">Token # (Auto/Manual)</Label>
                      <Input
                        value={tokenNumber}
                        onChange={(e) => setTokenNumber(e.target.value)}
                        placeholder="e.g. TK-012"
                        className="h-7 border-slate-700 bg-slate-900 font-mono text-xs text-slate-100"
                      />
                    </div>
                    <div className="space-y-1">
                      <Label className="text-[10px] text-slate-400">Customer Phone</Label>
                      <Input
                        value={customerPhone}
                        onChange={(e) => setCustomerPhone(e.target.value)}
                        placeholder="98xxxxxxxx"
                        className="h-7 border-slate-700 bg-slate-900 font-mono text-xs text-slate-100"
                      />
                    </div>
                  </div>
                </div>
              )}

              {/* Delivery Platform & Rider Card */}
              {orderMode === "delivery" && (
                <div className="space-y-2 rounded-lg border border-slate-700 bg-slate-800/90 p-2.5 text-xs">
                  <div className="flex items-center justify-between font-semibold text-slate-200">
                    <span className="flex items-center gap-1.5">
                      <Bike className="h-3.5 w-3.5 text-emerald-400" />
                      Delivery Order Details
                    </span>
                    <Badge
                      variant="outline"
                      className="border-emerald-500/40 bg-emerald-500/10 text-[10px] text-emerald-300"
                    >
                      Platform Dispatch
                    </Badge>
                  </div>
                  <div className="space-y-1">
                    <Label className="text-[10px] text-slate-400">Platform / Rider</Label>
                    <div className="flex flex-wrap gap-1">
                      {["Pathao Food", "Foodmandu", "Bhojdeals", "In-House Rider", "Other"].map(
                        (partner) => (
                          <button
                            key={partner}
                            type="button"
                            onClick={() => setDeliveryPartner(partner)}
                            className={`rounded px-2 py-0.5 text-[10px] font-medium transition-colors ${
                              deliveryPartner === partner
                                ? "bg-emerald-600 text-white"
                                : "border border-slate-700 bg-slate-900 text-slate-400 hover:text-slate-200"
                            }`}
                          >
                            {partner}
                          </button>
                        ),
                      )}
                    </div>
                  </div>
                  <div className="grid grid-cols-2 gap-2">
                    <div className="space-y-1">
                      <Label className="text-[10px] text-slate-400">Customer Phone</Label>
                      <Input
                        value={customerPhone}
                        onChange={(e) => setCustomerPhone(e.target.value)}
                        placeholder="98xxxxxxxx"
                        className="h-7 border-slate-700 bg-slate-900 font-mono text-xs text-slate-100"
                      />
                    </div>
                    <div className="space-y-1">
                      <Label className="text-[10px] text-slate-400">Delivery Fee (Rs.)</Label>
                      <Input
                        type="number"
                        min={0}
                        value={deliveryCharge || ""}
                        onChange={(e) => setDeliveryCharge(Number(e.target.value) || 0)}
                        placeholder="0"
                        className="h-7 border-slate-700 bg-slate-900 font-mono text-xs text-slate-100"
                      />
                    </div>
                  </div>
                  <div className="space-y-1">
                    <Label className="text-[10px] text-slate-400">Drop Address / Landmark</Label>
                    <Input
                      value={deliveryAddress}
                      onChange={(e) => setDeliveryAddress(e.target.value)}
                      placeholder="e.g. Jhamsikhel, near St. Mary's School"
                      className="h-7 border-slate-700 bg-slate-900 text-xs text-slate-100"
                    />
                  </div>
                </div>
              )}

              {/* Live Active KOT Accumulation Banner */}
              {currentBill && currentBill.lines.length > 0 && (
                <div className="rounded-lg border border-amber-500/40 bg-amber-500/10 p-2.5 text-xs text-amber-200">
                  <div className="flex items-center justify-between font-semibold">
                    <span className="flex items-center gap-1.5">
                      <Receipt className="h-3.5 w-3.5 text-amber-400" />
                      Accumulated Table Bill
                    </span>
                    <span>Rs. {currentBill.subtotal.toFixed(2)}</span>
                  </div>
                  <p className="mt-0.5 text-[11px] text-slate-300">
                    {currentBill.kotCount} KOT(s) active · Waiter: {currentBill.waiter || "—"}
                  </p>
                </div>
              )}

              {orderMode === "dine-in" && selectedTable && (
                <div className="space-y-2 rounded-lg border border-slate-700 bg-slate-800 p-2.5 text-xs">
                  <div className="flex items-center justify-between">
                    <span className="font-semibold text-slate-200">
                      Table {selectedTable.tableNumber}
                    </span>
                    <Badge variant="outline" className={statusColor(selectedTable.status)}>
                      {statusLabel(selectedTable.status)}
                    </Badge>
                  </div>
                  <div className="flex items-center gap-2">
                    <Users className="h-3.5 w-3.5 text-slate-400" />
                    <Input
                      type="number"
                      min={1}
                      value={guestCount}
                      onChange={(e) => setGuestCount(Number(e.target.value) || 1)}
                      className="h-7 w-16 border-slate-700 bg-slate-900 font-mono text-slate-100"
                    />
                    <span className="text-slate-400">guests</span>
                  </div>
                  {settings.waiterAssignment && (
                    <div className="flex items-center gap-2">
                      <User className="h-3.5 w-3.5 text-slate-400" />
                      <Input
                        value={waiter}
                        onChange={(e) => setWaiter(e.target.value)}
                        placeholder="Waiter Name"
                        className="h-7 border-slate-700 bg-slate-900 text-slate-100"
                      />
                    </div>
                  )}
                  {settings.orderNotes && (
                    <div className="flex items-center gap-2">
                      <Input
                        value={orderNotes}
                        onChange={(e) => setOrderNotes(e.target.value)}
                        placeholder="Order / Kitchen notes"
                        className="h-7 border-slate-700 bg-slate-900 text-slate-100"
                      />
                    </div>
                  )}
                </div>
              )}
            </div>

            {/* Cart Order Lines - Single-Line POS Ticket Rows */}
            <div className="min-h-0 flex-1 space-y-1.5 overflow-y-auto px-3 py-2.5 sm:px-4">
              {orderLines.map((line, idx) => (
                <div
                  key={`${line.itemId}-${idx}`}
                  className="group rounded-md border border-slate-800/80 bg-slate-800/50 p-1.5 text-xs shadow-2xs transition-colors hover:border-slate-700 hover:bg-slate-800 sm:p-2"
                >
                  {/* Main Row: Stepper | Item Name + Status | Price | Action Icons */}
                  <div className="flex items-center gap-2">
                    {/* Stepper */}
                    <div className="flex shrink-0 items-center rounded border border-slate-700 bg-slate-900/90">
                      <button
                        type="button"
                        onClick={() => updateQty(idx, -1)}
                        className="flex h-6 w-6 items-center justify-center rounded-l text-slate-300 transition-colors hover:bg-slate-800 hover:text-white active:scale-95"
                        title="Decrease quantity"
                      >
                        <Minus className="h-3 w-3" />
                      </button>
                      <span className="w-6 text-center font-mono text-xs font-bold text-slate-100">
                        {line.qty}
                      </span>
                      <button
                        type="button"
                        onClick={() => updateQty(idx, 1)}
                        className="flex h-6 w-6 items-center justify-center rounded-r text-slate-300 transition-colors hover:bg-slate-800 hover:text-white active:scale-95"
                        title="Increase quantity"
                      >
                        <Plus className="h-3 w-3" />
                      </button>
                    </div>

                    {/* Item Name & Details */}
                    <div className="min-w-0 flex-1 pr-1">
                      <div className="flex min-w-0 items-center gap-1.5">
                        <span
                          className="truncate text-xs font-semibold text-slate-100 sm:text-sm"
                          title={line.name}
                        >
                          {line.name}
                        </span>
                        {line.isExistingKot ? (
                          <Badge
                            variant="outline"
                            className="h-3.5 shrink-0 border-amber-500/50 bg-amber-950/30 px-1 py-0 text-[9px] font-medium text-amber-300"
                          >
                            Sent
                          </Badge>
                        ) : (
                          <span className="shrink-0 rounded border border-emerald-500/30 bg-emerald-950/40 px-1 py-0 text-[9px] font-bold text-emerald-400">
                            New
                          </span>
                        )}
                        {line.station && (
                          <span className="hidden shrink-0 font-mono text-[9px] text-slate-400 opacity-75 sm:inline">
                            [{line.station}]
                          </span>
                        )}
                      </div>
                    </div>

                    {/* Line Price */}
                    <div className="shrink-0 text-right">
                      <span className="font-mono text-xs font-bold text-slate-100 sm:text-sm">
                        Rs.{" "}
                        {(
                          ((Number(line.price) || 0) + (line.modifierPrice || 0)) *
                          line.qty
                        ).toFixed(2)}
                      </span>
                    </div>

                    {/* Action Buttons */}
                    <div className="flex shrink-0 items-center gap-0.5">
                      {!line.isExistingKot && (
                        <Button
                          size="icon"
                          variant="ghost"
                          className="h-6 w-6 text-slate-400 hover:bg-slate-700/60 hover:text-blue-300"
                          onClick={() => handleOpenModifierDialog(idx)}
                          title="Modifiers & Add-ons"
                        >
                          <SlidersHorizontal className="h-3 w-3" />
                        </Button>
                      )}
                      <Button
                        size="icon"
                        variant="ghost"
                        onClick={() => removeLine(idx)}
                        className="h-6 w-6 text-slate-400 hover:bg-red-950/30 hover:text-red-400"
                        title="Remove Item"
                      >
                        <Trash2 className="h-3 w-3" />
                      </Button>
                    </div>
                  </div>

                  {/* Subline for Modifiers (only shown if modifiers exist) */}
                  {line.modifiers && (
                    <div className="border-slate-750/50 mt-1 flex items-center justify-between border-t pt-1 pl-8 text-[11px] text-slate-400">
                      <div className="flex items-center gap-1.5 truncate">
                        <span className="truncate font-medium text-amber-300/90">
                          ↳ {line.modifiers}
                          {line.modifierPrice ? ` (+Rs. ${line.modifierPrice})` : ""}
                        </span>
                      </div>
                    </div>
                  )}
                </div>
              ))}
              {orderLines.length === 0 && (
                <div className="flex flex-col items-center justify-center py-12 text-center text-slate-400">
                  <div className="mb-2.5 flex h-12 w-12 items-center justify-center rounded-full border border-slate-700/60 bg-slate-800/80 text-slate-400">
                    <ShoppingCart className="h-6 w-6 opacity-60" />
                  </div>
                  <p className="text-sm font-semibold text-slate-200">No items on this bill</p>
                  <p className="mt-1 max-w-[220px] text-xs text-slate-400">
                    Tap any dish, beverage or quick pick from the menu to start order.
                  </p>
                </div>
              )}
            </div>

            {/* Mobile Sticky Compact Footer Summary & Actions (< md) */}
            <div className="shrink-0 space-y-2 border-t border-slate-800 bg-slate-900 p-3 shadow-lg md:hidden">
              <div className="space-y-1">
                <div className="flex flex-wrap items-center justify-between gap-x-2 text-[11px] text-slate-400">
                  <span>
                    Subtotal <span className="font-mono text-slate-300">Rs. {rawSubtotal.toFixed(2)}</span>
                    {configuredScPercent > 0 && (
                      <>
                        {" · "}S/C <span className="font-mono text-slate-300">Rs. {serviceChargeAmount.toFixed(2)}</span>
                      </>
                    )}
                  </span>
                  <span>
                    Tax{" "}
                    <span className="font-mono text-slate-300">
                      Rs. {isCompanyVatRegistered && taxableSubtotal > 0 && applyVat ? vatAmount.toFixed(2) : "0.00"}
                    </span>
                  </span>
                </div>

                <div className="flex items-baseline justify-between border-t border-slate-800 pt-1.5">
                  <span className="text-xs font-bold tracking-wide text-slate-300 uppercase">
                    Total Payable
                  </span>
                  <span className="font-mono text-base font-bold text-emerald-400 tabular-nums">
                    Rs. {finalPayableTotal.toFixed(2)}
                  </span>
                </div>
              </div>

              {!session && (
                <div className="flex items-center justify-between gap-2 rounded-md border border-amber-500/40 bg-amber-500/10 px-2.5 py-1.5 text-[11px] text-amber-200">
                  <span className="flex min-w-0 items-center gap-1.5 truncate font-medium">
                    <DoorOpen className="h-3.5 w-3.5 shrink-0 text-amber-400" />
                    <span className="truncate">Register Session Closed</span>
                  </span>
                  <span className="shrink-0 text-[10px] text-amber-300/90">Shift required</span>
                </div>
              )}

              <div className="flex items-center gap-2">
                {!session ? (
                  <Button
                    type="button"
                    size="sm"
                    onClick={() => setIsSessionModalOpen(true)}
                    className="h-9 flex-1 bg-amber-600 text-xs font-semibold text-white hover:bg-amber-700"
                  >
                    <DoorOpen className="mr-1.5 h-3.5 w-3.5" />
                    Open Shift
                  </Button>
                ) : (
                  <Button
                    type="button"
                    size="sm"
                    disabled={orderLines.length === 0 || checkingOut}
                    onClick={handleOpenSettlement}
                    className="h-9 flex-1 bg-emerald-600 text-xs font-bold text-white hover:bg-emerald-500"
                  >
                    <Receipt className="mr-1.5 h-3.5 w-3.5" />
                    Checkout
                  </Button>
                )}

                {settings.kot && (
                  <Button
                    type="button"
                    size="sm"
                    disabled={
                      pendingLines.length === 0 ||
                      sendingKot ||
                      (orderMode === "dine-in" && !selectedTable)
                    }
                    onClick={handleFireKot}
                    className="h-9 shrink-0 bg-blue-600 px-3 text-xs font-semibold text-white hover:bg-blue-500"
                  >
                    <UtensilsCrossed className="mr-1 h-3.5 w-3.5" />
                    {sendingKot
                      ? "Firing…"
                      : pendingLines.length > 0
                        ? `Send KOT (${pendingLines.length})`
                        : "Send KOT"}
                  </Button>
                )}

                <Button
                  type="button"
                  size="icon"
                  variant="outline"
                  disabled={orderLines.length === 0}
                  onClick={handleClearCurrentCart}
                  aria-label="Clear Cart"
                  className="size-9 shrink-0 border-slate-700 bg-slate-800/80 text-slate-300 hover:bg-slate-800 hover:text-red-400"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </Button>
              </div>
            </div>

            {/* Desktop Hospitality Summary & Actions Footer (>= md) */}
            <div className="hidden shrink-0 space-y-2.5 border-t border-slate-800 bg-slate-900/95 p-3 shadow-lg md:block sm:p-4">
              <div className="space-y-1 text-xs">
                <div className="flex justify-between text-slate-400">
                  <span>Food & Drink Subtotal</span>
                  <span className="font-mono">Rs. {rawSubtotal.toFixed(2)}</span>
                </div>
                {configuredScPercent > 0 && (
                  <div className="flex justify-between text-slate-400">
                    <span>Service Charge ({configuredScPercent}%)</span>
                    <span className="font-mono">Rs. {serviceChargeAmount.toFixed(2)}</span>
                  </div>
                )}
                {isCompanyVatRegistered && taxableSubtotal > 0 && applyVat ? (
                  <div className="flex justify-between text-slate-400">
                    <span>Nepal VAT (13%)</span>
                    <span className="font-mono">Rs. {vatAmount.toFixed(2)}</span>
                  </div>
                ) : (
                  <div className="flex justify-between text-slate-500">
                    <span>
                      Tax {!isCompanyVatRegistered ? "(Non-VAT / PAN)" : "(Zero-Rated / Exempt)"}
                    </span>
                    <span className="font-mono">Rs. 0.00</span>
                  </div>
                )}
                {orderMode === "delivery" && effectiveDeliveryCharge > 0 && (
                  <div className="flex justify-between text-slate-400">
                    <span>Delivery Fee ({deliveryPartner})</span>
                    <span className="font-mono">Rs. {effectiveDeliveryCharge.toFixed(2)}</span>
                  </div>
                )}
                <div className="flex items-baseline justify-between border-t border-slate-800 pt-2 text-sm font-bold text-slate-100">
                  <span className="text-xs tracking-wide text-slate-300 uppercase">
                    Total Payable
                  </span>
                  <span className="font-mono text-base font-bold text-emerald-400 sm:text-lg">
                    Rs. {finalPayableTotal.toFixed(2)}
                  </span>
                </div>
              </div>

              {/* Action Buttons */}
              <div className="space-y-2 pt-1">
                {!session && (
                  <div className="space-y-1.5 rounded-lg border border-amber-500/40 bg-amber-500/10 p-2.5 text-xs text-amber-200">
                    <div className="flex items-center justify-between font-semibold">
                      <span className="flex items-center gap-1.5">
                        <DoorOpen className="h-4 w-4 text-amber-400" />
                        Register Session Closed
                      </span>
                    </div>
                    <p className="text-[11px] leading-relaxed text-slate-300">
                      POS transactions require an active shift session to balance the cash drawer.
                    </p>
                    <Button
                      size="sm"
                      className="h-7 w-full bg-amber-600 text-xs font-medium text-white hover:bg-amber-700"
                      onClick={() => setIsSessionModalOpen(true)}
                    >
                      Open Session to Enable Checkout
                    </Button>
                  </div>
                )}

                <Button
                  className="flex h-10 w-full items-center justify-center gap-2 rounded-lg bg-emerald-600 text-sm font-bold text-white shadow-md transition-all hover:bg-emerald-500 active:bg-emerald-700 sm:h-11"
                  disabled={orderLines.length === 0 || !session || checkingOut}
                  onClick={handleOpenSettlement}
                  title={
                    !session
                      ? "Open a register shift session first"
                      : orderLines.length === 0
                        ? "Add items or select an active table to checkout"
                        : isCompanyVatRegistered
                          ? "Settle Bill & Print Tax Invoice"
                          : "Settle Bill & Print Cash Bill"
                  }
                >
                  <Receipt className="h-4 w-4" />
                  Settle Bill / Checkout
                </Button>

                {settings.kot && (
                  <Button
                    className="flex h-9 w-full items-center justify-center gap-2 rounded-lg bg-blue-600 text-xs font-semibold text-white shadow-xs hover:bg-blue-500 active:bg-blue-700 sm:h-10 sm:text-sm"
                    disabled={
                      pendingLines.length === 0 ||
                      sendingKot ||
                      (orderMode === "dine-in" && !selectedTable)
                    }
                    onClick={handleFireKot}
                  >
                    <UtensilsCrossed className="h-4 w-4" />
                    {sendingKot
                      ? "Firing KOT…"
                      : pendingLines.length > 0
                        ? `Send to Kitchen (${pendingLines.length} new)`
                        : "Send to Kitchen"}
                  </Button>
                )}

                <Button
                  variant="outline"
                  className="h-7 w-full rounded-lg border border-slate-700 bg-slate-800/80 text-xs font-medium text-slate-300 hover:bg-slate-800 hover:text-red-400 sm:h-8"
                  disabled={orderLines.length === 0}
                  onClick={handleClearCurrentCart}
                >
                  Clear Cart
                </Button>
              </div>
            </div>
          </aside>
        </div>
      )}

      {/* Mobile Floating Cart Summary Bar */}
      {(activeTab === "floor" || activeTab === "menu") && mobileSection !== "cart" && (
        <div className="z-20 flex shrink-0 items-center justify-between border-t border-slate-800 bg-slate-900/95 p-3 backdrop-blur lg:hidden">
          <div className="min-w-0 pr-2">
            <p className="truncate text-[11px] font-medium text-slate-400">
              {selectedTable
                ? `Table ${selectedTable.tableNumber} (${statusLabel(selectedTable.status)})`
                : orderMode === "takeaway"
                  ? "Takeaway Counter"
                  : "Delivery Order"}
              {orderLines.length > 0
                ? ` · ${orderLines.reduce((acc, l) => acc + l.qty, 0)} item(s)`
                : ""}
            </p>
            <p className="font-mono text-sm font-bold text-emerald-400">
              Rs. {finalPayableTotal.toFixed(2)}
            </p>
          </div>
          <div className="flex shrink-0 items-center gap-2">
            <Button
              size="sm"
              variant="outline"
              onClick={() => setMobileSection("cart")}
              className="h-8 border border-slate-700 bg-slate-800 text-xs font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
            >
              View Cart{" "}
              {orderLines.length > 0 ? `(${orderLines.reduce((acc, l) => acc + l.qty, 0)})` : ""}
            </Button>
            <Button
              size="sm"
              disabled={orderLines.length === 0 || !session || checkingOut}
              onClick={handleOpenSettlement}
              className="h-8 bg-emerald-600 text-xs font-semibold text-white shadow-xs hover:bg-emerald-700"
            >
              <Receipt className="mr-1 h-3.5 w-3.5" />
              Checkout
            </Button>
          </div>
        </div>
      )}

      {/* Kitchen Display System (KDS) Tab */}
      {activeTab === "kds" && (
        <div className="flex flex-1 flex-col overflow-y-auto p-4">
          {/* Station Selector Bar */}
          <div className="mb-3 flex flex-wrap items-center gap-2 border-b border-slate-800 pb-3">
            <span className="mr-2 text-xs font-semibold tracking-wider text-slate-400 uppercase">
              Kitchen Station:
            </span>
            {[
              { id: "ALL", label: "All Stations", icon: ChefHat },
              { id: "KITCHEN", label: "Main Kitchen", icon: ChefHat },
              { id: "BAR", label: "Bar & Beverage", icon: Wine },
              { id: "TANDOOR", label: "Tandoor & Grill", icon: Flame },
              { id: "DESSERT", label: "Dessert & Bakery", icon: Cake },
            ].map((st) => {
              const Icon = st.icon;
              return (
                <button
                  key={st.id}
                  onClick={() => setKdsStationFilter(st.id)}
                  className={`flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-semibold transition-colors ${
                    kdsStationFilter === st.id
                      ? "bg-amber-600 text-white shadow-sm"
                      : "bg-slate-800 text-slate-400 hover:bg-slate-700 hover:text-slate-200"
                  }`}
                >
                  <Icon className="h-3.5 w-3.5" />
                  {st.label}
                </button>
              );
            })}
          </div>

          {/* Status Filters */}
          <div className="mb-4 flex flex-wrap items-center gap-2">
            {(["ALL", "PENDING", "PREPARING", "READY"] as const).map((f) => (
              <button
                key={f}
                onClick={() => setKdsFilter(f)}
                className={`rounded-md px-3 py-1.5 text-sm font-medium transition-colors ${
                  kdsFilter === f ? "bg-blue-600 text-white" : "text-slate-400 hover:bg-slate-800"
                }`}
              >
                {f === "ALL" ? "All Orders" : f === "PENDING" ? "New KOT" : f}
              </button>
            ))}
            <div className="ml-auto flex items-center gap-2">
              <Button
                variant="outline"
                size="sm"
                onClick={() => {
                  const nextState = !kdsSoundEnabled;
                  setKdsSoundEnabled(nextState);
                  if (nextState) playKitchenChime();
                  toast.info(
                    nextState ? "Kitchen audio chime enabled" : "Kitchen audio chime muted",
                  );
                }}
                className={`border text-xs ${
                  kdsSoundEnabled
                    ? "border-emerald-500/40 bg-emerald-950/30 text-emerald-300 hover:bg-emerald-900/40"
                    : "border-slate-700 bg-slate-800 text-slate-400 hover:bg-slate-700"
                }`}
                title={
                  kdsSoundEnabled
                    ? "Chime enabled. Click to mute."
                    : "Chime muted. Click to enable."
                }
              >
                {kdsSoundEnabled ? (
                  <>
                    <Volume2 className="mr-1.5 h-3.5 w-3.5 text-emerald-400" />
                    Chime Active
                  </>
                ) : (
                  <>
                    <VolumeX className="mr-1.5 h-3.5 w-3.5 text-slate-400" />
                    Muted
                  </>
                )}
              </Button>

              <div className="border-slate-750 hidden items-center gap-1.5 rounded-full border bg-slate-900 px-2.5 py-1 text-[11px] font-medium text-slate-300 sm:flex">
                <span className="flex h-2 w-2 animate-pulse rounded-full bg-emerald-400" />
                <span>Live (5s)</span>
              </div>

              <Button
                variant="outline"
                size="sm"
                onClick={loadKds}
                className="border border-slate-700 bg-slate-800 text-xs font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
              >
                <RefreshCw className="mr-1.5 h-3.5 w-3.5" />
                Refresh
              </Button>
            </div>
          </div>

          <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
            {kdsOrders
              .filter((o) => kdsFilter === "ALL" || o.status === kdsFilter)
              .map((o) => {
                const table = tables.find((t) => t.id === o.tableId);
                const lines = kdsLines[o.id] ?? [];
                return (
                  <Card key={o.id} className="border-slate-700 bg-slate-900 shadow-md">
                    <CardHeader className="pb-2">
                      <div className="flex items-center justify-between">
                        <div className="flex items-center gap-2">
                          <CardTitle className="text-sm font-bold">
                            {o.kotNumber || `KOT #${o.id}`}
                          </CardTitle>
                          <Badge variant="outline" className="bg-slate-800 text-[10px]">
                            Course {o.course}
                          </Badge>
                        </div>
                        <div className="flex items-center gap-1.5">
                          <Button
                            size="icon"
                            variant="ghost"
                            className="h-6 w-6 text-slate-400 hover:text-slate-100"
                            onClick={() => handleViewTicket(o.id)}
                            title="Print KOT Slip"
                          >
                            <Printer className="h-3.5 w-3.5" />
                          </Button>
                          <Badge
                            variant="outline"
                            className={
                              o.status === "PENDING"
                                ? "border-amber-500/40 bg-amber-500/20 text-amber-300"
                                : o.status === "PREPARING"
                                  ? "border-blue-500/40 bg-blue-500/20 text-blue-300"
                                  : "border-emerald-500/40 bg-emerald-500/20 text-emerald-300"
                            }
                          >
                            {o.status === "PENDING" ? "New" : o.status}
                          </Badge>
                        </div>
                      </div>
                      <p className="text-xs text-slate-400">
                        {o.tableId ? `Table ${table?.tableNumber ?? o.tableId}` : "Takeaway"} ·
                        Waiter: {o.waiter || "—"} · {new Date(o.firedAt).toLocaleTimeString()}
                      </p>
                    </CardHeader>
                    <CardContent className="space-y-2 text-xs">
                      {lines.map((l, idx) => (
                        <div key={idx} className="border-b border-slate-800 pb-1.5">
                          <div className="flex items-center justify-between">
                            <span className="font-medium text-slate-200">
                              {l.itemName}
                              <span className="ml-1.5 font-mono text-[10px] text-slate-400">
                                [{l.station || "KITCHEN"}]
                              </span>
                            </span>
                            <span className="font-bold text-slate-100">x{l.quantity}</span>
                          </div>
                          {l.modifiers && (
                            <p className="mt-0.5 text-[11px] font-medium text-amber-300">
                              Modifiers: {l.modifiers}
                            </p>
                          )}
                          {l.notes && (
                            <p className="text-[11px] text-slate-400 italic">Note: {l.notes}</p>
                          )}
                        </div>
                      ))}
                      {lines.length === 0 && (
                        <p className="text-slate-500">No items for this station</p>
                      )}
                      {o.notes && (
                        <p className="font-medium text-amber-300">Table Note: {o.notes}</p>
                      )}
                      <div className="flex gap-2 pt-2">
                        {o.status === "PENDING" && (
                          <Button
                            size="sm"
                            className="bg-blue-600 hover:bg-blue-700"
                            onClick={async () => {
                              await posRestaurantService.updateKitchenOrderStatus(
                                o.id,
                                "PREPARING",
                              );
                              toast.success(`Preparing ${o.kotNumber || `KOT #${o.id}`}`);
                              loadKds();
                            }}
                          >
                            Start Cooking
                          </Button>
                        )}
                        {o.status === "PREPARING" && (
                          <Button
                            size="sm"
                            className="bg-emerald-600 hover:bg-emerald-700"
                            onClick={async () => {
                              await posRestaurantService.updateKitchenOrderStatus(o.id, "READY");
                              toast.success(`${o.kotNumber || `KOT #${o.id}`} is Ready!`);
                              loadKds();
                            }}
                          >
                            Mark Ready
                          </Button>
                        )}
                        {o.status === "READY" && (
                          <Button
                            size="sm"
                            variant="outline"
                            className="border border-emerald-500/60 bg-emerald-950/30 font-medium text-emerald-300 hover:bg-emerald-900/50 hover:text-white"
                            onClick={async () => {
                              await posRestaurantService.updateKitchenOrderStatus(o.id, "SERVED");
                              toast.success(`${o.kotNumber || `KOT #${o.id}`} Served`);
                              loadKds();
                            }}
                          >
                            Mark Served
                          </Button>
                        )}
                      </div>
                    </CardContent>
                  </Card>
                );
              })}
            {kdsOrders.filter((o) => kdsFilter === "ALL" || o.status === kdsFilter).length ===
              0 && (
              <p className="col-span-full py-12 text-center text-sm text-slate-400">
                No active kitchen orders for this station.
              </p>
            )}
          </div>
        </div>
      )}

      {/* Hospitality Bill Settlement Dialog */}
      <Dialog open={isPaymentOpen} onOpenChange={setIsPaymentOpen}>
        <DialogContent
          showCloseButton={false}
          className="flex flex-col w-[calc(100vw-1rem)] sm:w-full max-w-2xl sm:max-w-2xl max-h-[92dvh] sm:max-h-[85vh] p-0 gap-0 overflow-hidden overflow-x-hidden rounded-xl border-slate-700 bg-slate-900 text-slate-100"
        >
          <DialogHeader className="shrink-0 border-b border-slate-800 px-4 py-3 sm:px-6 sm:py-4">
            <div className="flex items-start justify-between gap-3">
              <div className="flex min-w-0 flex-1 items-start gap-2.5">
                <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-emerald-500/10 text-emerald-400">
                  <Receipt className="size-4" />
                </div>
                <div className="min-w-0 flex-1 space-y-0.5 text-left">
                  <div className="flex flex-wrap items-center gap-2">
                    <DialogTitle className="text-base sm:text-lg font-semibold leading-snug text-left text-slate-100">
                      Checkout
                    </DialogTitle>
                    <Badge
                      variant="secondary"
                      className="border-slate-700 bg-slate-800 font-mono text-xs text-slate-200"
                    >
                      {selectedTable
                        ? `Table ${selectedTable.tableNumber}`
                        : orderMode === "dine-in"
                          ? "Dine-in"
                          : orderMode === "takeaway"
                            ? "Takeaway"
                            : "Delivery"}
                    </Badge>
                  </div>
                  <DialogDescription className="text-xs sm:text-sm text-slate-400">
                    {!isCompanyVatRegistered
                      ? "Restaurant Cash Bill (नगद बिल - Non-VAT Business)"
                      : customerPan.trim().length === 9
                        ? "Official B2B Tax Invoice (कर बिजक)"
                        : "Abbreviated Restaurant Cash Bill (संक्षिप्त कर बिजक)"}
                  </DialogDescription>
                </div>
              </div>
              <DialogClose asChild>
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  className="size-8 shrink-0 -mr-1 -mt-1 text-slate-400 hover:bg-slate-800 hover:text-white"
                  aria-label="Close"
                >
                  <X className="size-4" />
                </Button>
              </DialogClose>
            </div>
          </DialogHeader>

          <div className="min-h-0 flex-1 overflow-y-auto overflow-x-hidden px-4 py-4 sm:px-6 space-y-4 text-sm">
            {/* Customer & PAN Selection */}
            <div className="rounded-lg border border-slate-750 bg-slate-800/60 p-3 sm:p-4 space-y-3">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div className="min-w-0 space-y-1.5">
                  <div className="flex items-center justify-between gap-2">
                    <Label className={cn("text-xs", requiresRegisteredCustomer && !hasRegisteredCustomer ? "font-semibold text-amber-300" : "text-slate-300")}>
                      Customer
                    </Label>
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      className="h-auto shrink-0 rounded border border-slate-700 bg-slate-800/80 px-2 py-0.5 text-xs text-emerald-400 hover:bg-slate-700 hover:text-emerald-300"
                      onClick={() => { setQuickAddOpen((open) => !open); setQuickAddError(null); }}
                    >
                      <UserPlus className="mr-1 size-3.5" />New Customer
                    </Button>
                  </div>
                  <Select
                    value={settlementCustomerId}
                    onValueChange={(val) => {
                      setSettlementCustomerId(val);
                      const cust = visibleCustomers.find((c) => String(c.id) === val);
                      setCustomerPan(cust?.panNumber ?? "");
                    }}
                  >
                    <SelectTrigger
                      className={cn(
                        "h-9 w-full min-w-0 bg-slate-900 text-xs text-slate-100",
                        requiresRegisteredCustomer && !hasRegisteredCustomer
                          ? "border-amber-400 ring-1 ring-amber-400"
                          : "border-slate-700"
                      )}
                    >
                      <SelectValue placeholder="Walk-in Customer" />
                    </SelectTrigger>
                    <SelectContent className="border-slate-700 bg-slate-900 text-slate-100">
                      <SelectItem value="walk-in">Walk-in Customer</SelectItem>
                      {visibleCustomers.map((c) => (
                        <SelectItem key={c.id} value={String(c.id)}>
                          {c.name} {c.panNumber ? `(${c.panNumber})` : ""}
                        </SelectItem>
                      ))}
                      <div className="border-t border-slate-700 p-1">
                        <button
                          type="button"
                          className="flex w-full items-center rounded border border-slate-700 bg-slate-800/80 px-2 py-1.5 text-xs text-emerald-400 hover:bg-slate-700"
                          onPointerDown={(event) => event.preventDefault()}
                          onClick={(event) => {
                            event.preventDefault();
                            event.stopPropagation();
                            setQuickAddOpen(true);
                            setQuickAddError(null);
                          }}
                        >
                          <UserPlus className="mr-2 size-3.5" />+ New Customer
                        </button>
                      </div>
                    </SelectContent>
                  </Select>
                  {requiresRegisteredCustomer && !hasRegisteredCustomer && (
                    <p className="text-[11px] font-medium text-amber-300">
                      Select a registered customer for Credit / Due billing
                    </p>
                  )}
                  {requiresRegisteredCustomer && hasRegisteredCustomer && (
                    <div className="rounded border border-blue-500/30 bg-blue-500/10 p-2 text-[11px] text-blue-200">
                      Credit Limit: {customerCreditLimit == null ? "Not configured" : `Rs. ${Number(customerCreditLimit).toFixed(2)}`}
                      {customerCreditLimit != null && <> · Available Credit: {isCustomerStatementLoading ? "Checking…" : `Rs. ${availableCredit?.toFixed(2)}`}</>}
                    </div>
                  )}
                </div>

                <div className="min-w-0 space-y-1.5">
                  <Label htmlFor="cust-pan" className="block text-xs text-slate-300">
                    Buyer PAN (9 Digits{isCompanyVatRegistered ? " for Tax Invoice" : ""})
                  </Label>
                  <Input
                    id="cust-pan"
                    value={customerPan}
                    onChange={(e) => setCustomerPan(e.target.value)}
                    placeholder="e.g. 601234567"
                    maxLength={9}
                    className="h-9 w-full min-w-0 border-slate-700 bg-slate-900 text-xs text-slate-100"
                  />
                </div>
              </div>

              {quickAddOpen && (
                <div className="space-y-2 rounded-md border border-emerald-500/40 bg-slate-900/90 p-3">
                  <div className="flex items-center justify-between">
                    <p className="text-xs font-semibold text-emerald-300">Quick Add Customer</p>
                    <button
                      type="button"
                      onClick={() => { setQuickAddOpen(false); setQuickAddError(null); }}
                      className="text-[11px] text-slate-400 hover:text-white"
                    >
                      Close
                    </button>
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                    <div className="min-w-0 space-y-1">
                      <Label htmlFor="pos-quick-customer-name" className="text-[11px] text-slate-300">Name *</Label>
                      <Input
                        id="pos-quick-customer-name"
                        value={quickAddName}
                        maxLength={255}
                        onChange={(event) => setQuickAddName(event.target.value)}
                        placeholder="Customer name"
                        className="h-8 w-full min-w-0 border-slate-700 bg-slate-950 text-xs"
                      />
                    </div>
                    <div className="min-w-0 space-y-1">
                      <Label htmlFor="pos-quick-customer-phone" className="text-[11px] text-slate-300">Phone *</Label>
                      <Input
                        id="pos-quick-customer-phone"
                        value={quickAddPhone}
                        maxLength={32}
                        onChange={(event) => setQuickAddPhone(event.target.value)}
                        placeholder="Phone number"
                        className="h-8 w-full min-w-0 border-slate-700 bg-slate-950 text-xs"
                      />
                    </div>
                    <div className="min-w-0 space-y-1">
                      <Label htmlFor="pos-quick-customer-pan" className="text-[11px] text-slate-300">PAN / VAT Number</Label>
                      <Input
                        id="pos-quick-customer-pan"
                        value={quickAddPan}
                        maxLength={9}
                        inputMode="numeric"
                        onChange={(event) => setQuickAddPan(event.target.value.replace(/\D/g, "").slice(0, 9))}
                        placeholder="9 digits, optional"
                        className="h-8 w-full min-w-0 border-slate-700 bg-slate-950 text-xs"
                      />
                    </div>
                    <div className="min-w-0 space-y-1">
                      <Label htmlFor="pos-quick-customer-credit" className="text-[11px] text-slate-300">Credit Limit</Label>
                      <Input
                        id="pos-quick-customer-credit"
                        type="number"
                        min="0"
                        step="0.01"
                        value={quickAddCreditLimit}
                        onChange={(event) => setQuickAddCreditLimit(event.target.value)}
                        placeholder="Optional"
                        className="h-8 w-full min-w-0 border-slate-700 bg-slate-950 text-xs"
                      />
                    </div>
                  </div>
                  {quickAddPan && quickAddPan.length === 9 && (
                    <p className="text-[10px] text-slate-400">PAN will be copied to Buyer PAN on this bill.</p>
                  )}
                  {quickAddError && <p className="text-[11px] text-red-300" role="alert">{quickAddError}</p>}
                  <div className="flex justify-end">
                    <Button
                      type="button"
                      size="sm"
                      disabled={isCreatingCustomer || !quickAddName.trim() || !quickAddPhone.trim()}
                      onClick={handleQuickAddCustomer}
                      className="h-8 bg-emerald-600 text-xs hover:bg-emerald-700"
                    >
                      {isCreatingCustomer ? <><Loader2 className="mr-1.5 size-3.5 animate-spin" />Saving…</> : "Save & Select"}
                    </Button>
                  </div>
                </div>
              )}
            </div>

            {/* Bill Calculation Breakdown Card */}
            <div className="space-y-2.5 rounded-lg border border-slate-750 bg-slate-800/40 p-3 sm:p-4 text-xs">
              <div className="flex items-center justify-between gap-2 text-slate-300">
                <span className="min-w-0">Food & Drink Subtotal</span>
                <span className="shrink-0 font-mono tabular-nums text-right">
                  Rs. {rawSubtotal.toFixed(2)}
                </span>
              </div>

              {/* Discount Selector */}
              <div className="space-y-2 border-t border-slate-800 pt-2">
                <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
                  <span className="font-semibold text-slate-300">Hospitality Discount:</span>
                  <div className="flex flex-wrap gap-1.5">
                    {(["NONE", "5%", "10%", "15%", "CUSTOM"] as const).map((t) => (
                      <button
                        key={t}
                        type="button"
                        onClick={() => setDiscountType(t)}
                        className={`rounded px-2.5 py-1 text-[11px] font-medium transition-colors ${
                          discountType === t
                            ? "bg-blue-600 font-bold text-white"
                            : "border border-slate-700 bg-slate-800 text-slate-400 hover:bg-slate-700"
                        }`}
                      >
                        {t === "NONE" ? "0%" : t === "CUSTOM" ? "Custom" : t}
                      </button>
                    ))}
                  </div>
                </div>

                {discountType === "CUSTOM" && (
                  <div className="flex items-center gap-2">
                    <Label className="shrink-0 text-[11px] text-slate-400">Discount Rs:</Label>
                    <Input
                      type="number"
                      min={0}
                      max={rawSubtotal}
                      value={customDiscountValue}
                      onChange={(e) => setCustomDiscountValue(e.target.value)}
                      placeholder="Amount"
                      className="h-8 w-28 min-w-0 border-slate-700 bg-slate-900 text-xs text-slate-100"
                    />
                  </div>
                )}

                {computedDiscount > 0 && (
                  <div className="flex flex-col sm:flex-row sm:items-center gap-1.5 sm:gap-2">
                    <Label className="shrink-0 text-[11px] text-slate-400">Discount Reason:</Label>
                    <Input
                      value={discountReason}
                      onChange={(e) => setDiscountReason(e.target.value)}
                      placeholder="e.g. Staff Courtesy, VIP Guest, Manager Discretion"
                      className="h-8 w-full min-w-0 flex-1 border-slate-700 bg-slate-900 text-xs text-slate-100"
                    />
                  </div>
                )}

                {computedDiscount > 0 && (
                  <div className="flex items-center justify-between gap-2 pt-1 font-medium text-amber-400">
                    <span className="min-w-0">Discount Applied ({discountType})</span>
                    <span className="shrink-0 font-mono tabular-nums text-right">
                      - Rs. {computedDiscount.toFixed(2)}
                    </span>
                  </div>
                )}
              </div>

              {/* Service Charge & VAT Checkboxes */}
              <div className="space-y-2 border-t border-slate-800 pt-2">
                {configuredScPercent > 0 && (
                  <div className="flex items-start justify-between gap-2">
                    <div className="flex min-w-0 flex-1 items-start space-x-2">
                      <Checkbox
                        id="sc-toggle"
                        checked={applyServiceCharge}
                        onCheckedChange={(c) => setApplyServiceCharge(!!c)}
                        className="mt-0.5 shrink-0"
                      />
                      <Label
                        htmlFor="sc-toggle"
                        className="min-w-0 cursor-pointer text-xs leading-tight text-slate-300"
                      >
                        Nepal Hospitality Service Charge ({configuredScPercent}%)
                      </Label>
                    </div>
                    <span className="shrink-0 font-mono tabular-nums text-right text-slate-300">
                      + Rs. {serviceChargeAmount.toFixed(2)}
                    </span>
                  </div>
                )}

                <div className="flex items-start justify-between gap-2">
                  <div className="flex min-w-0 flex-1 items-start space-x-2">
                    <Checkbox
                      id="vat-toggle"
                      checked={applyVat && isCompanyVatRegistered && taxableSubtotal > 0}
                      disabled={!isCompanyVatRegistered || taxableSubtotal === 0}
                      onCheckedChange={(c) => setApplyVat(!!c)}
                      className="mt-0.5 shrink-0"
                    />
                    <Label
                      htmlFor="vat-toggle"
                      className={cn(
                        "min-w-0 flex-wrap cursor-pointer text-xs leading-tight text-slate-300",
                        (!isCompanyVatRegistered || taxableSubtotal === 0) &&
                          "cursor-not-allowed opacity-60",
                      )}
                    >
                      <span>Nepal Value Added Tax (13% VAT)</span>
                      {!isCompanyVatRegistered && (
                        <span className="ml-1 inline-block text-[10px] font-normal text-amber-400">
                          (Non-VAT Business)
                        </span>
                      )}
                      {isCompanyVatRegistered && taxableSubtotal === 0 && (
                        <span className="ml-1 inline-block text-[10px] font-normal text-sky-400">
                          (Zero-Rated / Exempt Items)
                        </span>
                      )}
                    </Label>
                  </div>
                  <span className="shrink-0 font-mono tabular-nums text-right text-slate-300">
                    + Rs. {vatAmount.toFixed(2)}
                  </span>
                </div>
              </div>

              {orderMode === "delivery" && effectiveDeliveryCharge > 0 && (
                <div className="flex items-center justify-between gap-2 border-t border-slate-800 pt-1 text-xs text-slate-300">
                  <span className="min-w-0">Delivery Charge ({deliveryPartner})</span>
                  <span className="shrink-0 font-mono tabular-nums text-right text-slate-300">
                    + Rs. {effectiveDeliveryCharge.toFixed(2)}
                  </span>
                </div>
              )}

              {/* Grand Total */}
              {applyCashRounding && cashRoundingDifference !== 0 && (
                <div className="flex items-center justify-between gap-2 border-t border-slate-800 pt-1 text-xs text-slate-400">
                  <span className="min-w-0">Cash Rounding (Paisa adjustment)</span>
                  <span className="shrink-0 font-mono tabular-nums text-right">
                    {cashRoundingDifference > 0 ? "+" : ""}Rs. {cashRoundingDifference.toFixed(2)}
                  </span>
                </div>
              )}
              <div className="flex items-center justify-between gap-2 border-t border-slate-700 pt-2 text-sm font-bold text-slate-100">
                <span className="min-w-0 text-sm sm:text-base text-emerald-400">Grand Total Due</span>
                <span className="shrink-0 font-mono text-base sm:text-lg text-emerald-400 tabular-nums text-right">
                  Rs. {finalPayableTotal.toFixed(2)}
                </span>
              </div>
            </div>

            {/* Payment Mode Selector Tabs */}
            <div className="space-y-2">
              <Label className="text-[11px] font-semibold tracking-wider text-slate-300 uppercase">
                Select Payment Mode
              </Label>
              <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5">
                {availablePaymentMethods.map((m) => {
                  const Icon = m.icon;
                  const isSelected = selectedPaymentMethod === m.id;
                  return (
                    <button
                      key={m.id}
                      type="button"
                      onClick={() => setSelectedPaymentMethod(m.id)}
                      className={`flex w-full min-w-0 flex-col items-center justify-center rounded-lg border p-2.5 text-center transition-all ${
                        isSelected
                          ? "border-blue-400 bg-blue-600 text-white shadow-md ring-1 ring-blue-400"
                          : "border-slate-700 bg-slate-800 text-slate-300 hover:bg-slate-700"
                      }`}
                    >
                      <Icon className="mb-1 h-5 w-5 shrink-0" />
                      <span className="w-full truncate text-[11px] font-semibold">{m.label}</span>
                    </button>
                  );
                })}
              </div>
            </div>

            {/* Cash Tender & Change Mode */}
            {selectedPaymentMethod === "CASH" && (
              <div className="space-y-2.5 rounded-lg border border-slate-750 bg-slate-800/60 p-3">
                <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
                  <Label htmlFor="tender-input" className="text-xs font-medium text-slate-300">
                    Cash Tendered from Customer (Rs.)
                  </Label>
                  <div className="flex flex-wrap gap-1.5">
                    {[Math.ceil(finalPayableTotal), 500, 1000, 2000].map((amt) => (
                      <button
                        key={amt}
                        type="button"
                        onClick={() => setAmountTenderedInput(String(amt))}
                        className="rounded bg-slate-700 px-2 py-0.5 font-mono text-[10px] text-slate-200 hover:bg-slate-600"
                      >
                        {amt === Math.ceil(finalPayableTotal) ? "Exact" : `Rs. ${amt}`}
                      </button>
                    ))}
                  </div>
                </div>

                <Input
                  id="tender-input"
                  type="number"
                  step="0.01"
                  min={0}
                  value={amountTenderedInput}
                  onChange={(e) => setAmountTenderedInput(e.target.value)}
                  placeholder={`Exact: Rs. ${finalPayableTotal.toFixed(2)}`}
                  className="h-11 w-full min-w-0 border-slate-700 bg-slate-900 font-mono text-lg text-slate-100"
                />

                {hasTendered && (
                  <div
                    className={`flex items-center justify-between gap-2 rounded p-2 text-xs font-semibold ${
                      isCashShort
                        ? "border border-red-500/30 bg-red-500/20 text-red-300"
                        : "border border-emerald-500/30 bg-emerald-500/20 text-emerald-300"
                    }`}
                  >
                    <span className="min-w-0">
                      {isCashShort ? "⚠ Short Cash Tendered:" : "Change to Return to Guest:"}
                    </span>
                    <span className="shrink-0 font-mono text-sm tabular-nums text-right">
                      Rs.{" "}
                      {isCashShort
                        ? (finalPayableTotal - tenderedVal).toFixed(2)
                        : cashChange.toFixed(2)}
                    </span>
                  </div>
                )}
              </div>
            )}

            {/* Digital Wallet / QR Mode */}
            {selectedPaymentMethod === "DIGITAL_WALLET" && (
              <div className="space-y-3 rounded-lg border border-slate-750 bg-slate-800/60 p-3 text-xs">
                <div className="rounded-md border border-slate-700 bg-slate-900 p-3 space-y-2.5">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-semibold text-slate-200">
                      Centralized Digital / QR Checkout
                    </span>
                    <span className="font-mono font-bold text-emerald-400 tabular-nums">
                      Rs. {unroundedPayableTotal.toFixed(2)}
                    </span>
                  </div>

                  {loadingGatewayProviders ? (
                    <div className="flex items-center gap-2 text-[11px] text-slate-400 py-1">
                      <Loader2 className="h-3.5 w-3.5 animate-spin" />
                      Checking enabled gateways for this branch…
                    </div>
                  ) : verifiedGatewayPayment ? (
                    <div className="rounded border border-emerald-500/40 bg-emerald-500/10 p-2.5 text-emerald-300 space-y-1">
                      <div className="font-semibold">
                        Paid ✓ ({verifiedGatewayPayment.provider})
                      </div>
                      <div className="font-mono text-[11px] text-emerald-200/90">
                        Ref: {verifiedGatewayPayment.internalRef}
                        {verifiedGatewayPayment.providerRef
                          ? ` · Txn: ${verifiedGatewayPayment.providerRef}`
                          : ""}
                      </div>
                    </div>
                  ) : !isDigitalAmountPositive ? (
                    <div className="rounded border border-amber-500/40 bg-amber-500/10 p-2.5 text-[11px] text-amber-200">
                      Payable amount must be greater than Rs. 0.00 to launch a gateway payment.
                    </div>
                  ) : hasEnabledGatewayProviders ? (
                    <div className="space-y-2.5">
                      <div className="flex flex-wrap gap-1.5">
                        {enabledGatewayProviders.map((gp) => (
                          <Badge
                            key={gp.provider}
                            variant="outline"
                            className="border-emerald-500/40 bg-emerald-500/10 text-emerald-300 text-[10px]"
                          >
                            {gp.provider}
                            {gp.qrMode === "STATIC_QR"
                              ? " · Static QR"
                              : gp.qrMode === "DYNAMIC_API"
                                ? " · Dynamic QR"
                                : ""}
                          </Badge>
                        ))}
                      </div>
                      <Button
                        type="button"
                        onClick={() => setIsGatewayModalOpen(true)}
                        className="w-full bg-emerald-600 font-semibold text-white hover:bg-emerald-700"
                      >
                        <Wallet className="mr-2 h-4 w-4" />
                        {hasDynamicGatewayProviders
                          ? `Launch Dynamic QR / Gateway (Rs. ${unroundedPayableTotal.toFixed(2)})`
                          : `Open Gateway / Manual QR Confirmation (Rs. ${unroundedPayableTotal.toFixed(2)})`}
                      </Button>
                    </div>
                  ) : (
                    <div className="rounded border border-amber-500/40 bg-amber-500/10 p-2.5 text-[11px] text-amber-200 space-y-1">
                      <p className="font-semibold">
                        No payment gateway configured for this branch
                      </p>
                      <p className="text-amber-200/80">
                        Configure eSewa, Khalti, Fonepay QR, or Bank Transfer under{" "}
                        <Link
                          href={
                            selectedCompany?.id
                              ? `/companies/${selectedCompany.id}/settings?tab=payments`
                              : "/companies"
                          }
                          onClick={() => setIsPaymentOpen(false)}
                          className="font-medium text-amber-100 underline underline-offset-2 hover:text-white"
                        >
                          Company Settings → Payment Gateways
                        </Link>
                        , or record a manual Trace ID / Reference below.
                      </p>
                    </div>
                  )}
                </div>

                {!verifiedGatewayPayment && !hasDynamicGatewayProviders && (
                  <div className="min-w-0 space-y-1">
                    <Label htmlFor="qr-ref" className="text-xs text-slate-300">
                      Manual Trace ID / Reference Confirmation (Static QR / Bank Transfer)
                    </Label>
                    <Input
                      id="qr-ref"
                      value={settlementRef}
                      onChange={(e) => setSettlementRef(e.target.value)}
                      placeholder="e.g. Fonepay Txn / Trace #12948"
                      className="h-9 w-full min-w-0 border-slate-700 bg-slate-900 text-xs text-slate-100"
                    />
                  </div>
                )}
                {!verifiedGatewayPayment && hasDynamicGatewayProviders && (
                  <p className="text-[11px] text-slate-400">
                    Settle &amp; Print Tax Invoice unlocks automatically once gateway confirmation completes.
                  </p>
                )}
              </div>
            )}

            {/* Card Swipe Mode */}
            {selectedPaymentMethod === "CARD" && (
              <div className="space-y-2 rounded-lg border border-slate-750 bg-slate-800/60 p-3 text-xs">
                <div className="min-w-0 space-y-1">
                  <Label htmlFor="card-ref" className="text-xs text-slate-300">
                    POS Machine Auth / Slip Reference
                  </Label>
                  <Input
                    id="card-ref"
                    value={settlementRef}
                    onChange={(e) => setSettlementRef(e.target.value)}
                    placeholder="e.g. Visa/Mastercard Auth #847291"
                    className="h-9 w-full min-w-0 border-slate-700 bg-slate-900 text-xs text-slate-100"
                  />
                </div>
              </div>
            )}

            {/* Hotel Room Charge Mode */}
            {selectedPaymentMethod === "ROOM_CHARGE" && (
              <div className="space-y-3 rounded-lg border border-amber-500/30 bg-slate-800/60 p-3 text-xs">
                <div className="flex items-center gap-2 font-semibold text-amber-300">
                  <Building2 className="h-4 w-4 shrink-0" />
                  <span>Hotel Guest Room Charge</span>
                </div>
                <p className="text-[11px] text-slate-400">
                  This bill will be charged to the guest room folio and settled upon room checkout.
                </p>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                  <div className="min-w-0 space-y-1">
                    <Label htmlFor="room-no" className="text-xs text-slate-300">
                      Room Number *
                    </Label>
                    <Input
                      id="room-no"
                      value={roomNumber}
                      onChange={(e) => setRoomNumber(e.target.value)}
                      placeholder="e.g. 204, Suite-1"
                      required
                      className="h-9 w-full min-w-0 border-slate-700 bg-slate-900 text-xs font-semibold text-slate-100"
                    />
                  </div>
                  <div className="min-w-0 space-y-1">
                    <Label htmlFor="guest-name" className="text-xs text-slate-300">
                      Guest Name
                    </Label>
                    <Input
                      id="guest-name"
                      value={guestName}
                      onChange={(e) => setGuestName(e.target.value)}
                      placeholder="e.g. Ramesh Thapa"
                      className="h-9 w-full min-w-0 border-slate-700 bg-slate-900 text-xs text-slate-100"
                    />
                  </div>
                </div>
              </div>
            )}

            {selectedPaymentMethod === "CREDIT" && (
              <div className="rounded-lg border border-amber-500/30 bg-amber-500/10 p-3 text-xs text-amber-100">
                This sale will be recorded as an open customer due. Select a registered customer above.
              </div>
            )}

            {/* Split Payment Mode */}
            {selectedPaymentMethod === "SPLIT" && (
              <div className="space-y-3 rounded-lg border border-slate-750 bg-slate-800/60 p-3 text-xs">
                <div className="flex items-center gap-2 font-semibold text-blue-300">
                  <Split className="h-4 w-4 shrink-0" />
                  <span>Split Tender Payment</span>
                </div>
                <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
                  <div className="min-w-0 space-y-1">
                    <Label htmlFor="split-cash" className="text-xs text-slate-300">
                      Cash Amount (Rs.)
                    </Label>
                    <Input
                      id="split-cash"
                      type="number"
                      step="0.01"
                      min={0}
                      value={splitCash}
                      onChange={(e) => setSplitCash(e.target.value)}
                      placeholder="e.g. 500"
                      className="h-9 w-full min-w-0 border-slate-700 bg-slate-900 font-mono text-xs text-slate-100"
                    />
                  </div>
                  <div className="min-w-0 space-y-1">
                    <Label htmlFor="split-qr" className="text-xs text-slate-300">
                      Fonepay / QR (Rs.)
                    </Label>
                    <Input
                      id="split-qr"
                      type="number"
                      step="0.01"
                      min={0}
                      value={splitQr}
                      onChange={(e) => setSplitQr(e.target.value)}
                      placeholder="e.g. 300"
                      className="h-9 w-full min-w-0 border-slate-700 bg-slate-900 font-mono text-xs text-slate-100"
                    />
                  </div>
                  <div className="min-w-0 space-y-1">
                    <Label htmlFor="split-card" className="text-xs text-slate-300">
                      Card (Rs.)
                    </Label>
                    <Input
                      id="split-card"
                      type="number"
                      step="0.01"
                      min={0}
                      value={splitCard}
                      onChange={(e) => setSplitCard(e.target.value)}
                      placeholder="e.g. 200"
                      className="h-9 w-full min-w-0 border-slate-700 bg-slate-900 font-mono text-xs text-slate-100"
                    />
                  </div>
                </div>
                <div className="flex items-center justify-between gap-2 rounded border border-slate-700 bg-slate-900/70 p-2">
                  <span className="min-w-0 text-slate-300">Credit / Due remainder</span>
                  <span className={cn("shrink-0 font-mono font-semibold tabular-nums text-right", splitCreditRemainder > 0 ? "text-amber-300" : "text-emerald-300")}>
                    Rs. {splitCreditRemainder.toFixed(2)}
                  </span>
                </div>
                {splitTenderExceedsTotal && <p className="text-[11px] text-red-300">Cash and QR/card amounts exceed the bill total.</p>}
                {splitTenderNegative && <p className="text-[11px] text-red-300">Tender amounts cannot be negative.</p>}
                {splitRequiresCustomer && !hasRegisteredCustomer && <p className="text-[11px] font-medium text-amber-300">Select a registered customer for Credit / Due billing.</p>}
              </div>
            )}
          </div>

          <DialogFooter className="shrink-0 border-t border-slate-800 bg-slate-900 px-4 py-3 sm:px-6 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-center justify-between gap-2 text-xs sm:text-sm min-w-0">
              <span className="font-medium text-slate-400">Grand Total Due</span>
              <span className="font-mono text-base font-bold text-emerald-400 tabular-nums sm:ml-2">
                Rs. {finalPayableTotal.toFixed(2)}
              </span>
            </div>
            <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2 w-full sm:w-auto">
              <Button
                type="button"
                variant="outline"
                onClick={() => setIsPaymentOpen(false)}
                className="w-full sm:w-auto border-slate-700 bg-slate-800 font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
              >
                Cancel
              </Button>
              <Button
                type="button"
                disabled={
                  checkingOut ||
                  isCashShort ||
                  isDigitalSettlementBlocked ||
                  (selectedPaymentMethod === "ROOM_CHARGE" && !roomNumber.trim()) ||
                  (requiresRegisteredCustomer && !hasRegisteredCustomer) ||
                  (selectedPaymentMethod === "SPLIT" && (splitTenderExceedsTotal || splitTenderNegative))
                }
                onClick={() => void handleExecuteCheckout()}
                className="w-full sm:w-auto bg-emerald-600 font-semibold text-white hover:bg-emerald-700"
              >
                {checkingOut
                  ? "Settling Bill…"
                  : selectedPaymentMethod === "CREDIT"
                    ? "Record Credit Bill"
                    : isCompanyVatRegistered
                      ? "Settle & Print Tax Invoice"
                      : "Settle & Print Cash Bill"}
              </Button>
            </div>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <PaymentCheckoutModal
        open={isGatewayModalOpen}
        onOpenChange={setIsGatewayModalOpen}
        companyId={selectedCompany?.id ?? 0}
        branchId={activeBranchId}
        amount={unroundedPayableTotal}
        sourceType="POS_ORDER"
        sourceId={selectedTable ? selectedTable.id : null}
        description={
          selectedTable
            ? `Table ${selectedTable.tableNumber} Restaurant POS Bill`
            : "Restaurant POS Bill"
        }
        onConfirmed={({ status, provider, internalRef, providerRef }) => {
          if (status !== "CONFIRMED") {
            return;
          }
          const refLabel = providerRef
            ? `${provider}:${internalRef} (${providerRef})`
            : `${provider}:${internalRef}`;
          lastGatewayRefString.current = refLabel;
          setVerifiedGatewayPayment({
            status,
            provider,
            internalRef,
            providerRef,
            amount: unroundedPayableTotal,
          });
          setSettlementRef(refLabel);
          setIsGatewayModalOpen(false);
          void handleExecuteCheckout(refLabel);
        }}
      />

      {/* Customer 80mm Printable Tax Invoice Receipt Dialog */}
      {(() => {
        const receiptSlipContent = completedTx ? (
          <>
            <div className="mb-2 border-b border-dashed border-slate-400 pb-2 text-center">
              <h3 className="text-sm font-bold tracking-wider uppercase">
                {selectedCompany?.name || "RESTAURANT & CAFE"}
              </h3>
              <p className="text-[10px] text-slate-600">Kathmandu, Nepal</p>
              <p className="text-[10px] font-bold text-slate-600">
                Hospitality POS · Nepal IRD Compliant
              </p>
              <p className="mt-1 text-[11px] font-bold text-slate-800">
                {isCompanyVatRegistered
                  ? completedTx.paymentMethod === "CREDIT"
                    ? "*** CREDIT TAX INVOICE (उधारो कर विजक) ***"
                    : "*** TAX INVOICE (कर विजक) ***"
                  : completedTx.paymentMethod === "CREDIT"
                    ? "*** CREDIT BILL (उधारो बिल) ***"
                    : completedTx.paymentMethod === "SPLIT" && (completedTx.splitCreditRemainder ?? 0) > 0
                      ? "*** SPLIT BILL (आंशिक नगद / उधारो बिल) ***"
                      : "*** CASH BILL (नगद बिल) ***"}
              </p>
              {completedTx.printCount && completedTx.printCount > 1 && (
                <p className="mt-0.5 text-[10px] font-bold tracking-wider text-red-600 uppercase print:text-black">
                  *** प्रतिलिपि / COPY (Copy #{completedTx.printCount - 1}) ***
                </p>
              )}
            </div>

            <div className="mb-2 space-y-1 border-b border-dashed border-slate-400 pb-2 text-[10px]">
              <div className="flex items-baseline justify-between gap-2">
                <span className="shrink-0 text-slate-600">Invoice #:</span>
                <span className="min-w-0 text-right font-bold break-all tabular-nums">
                  {completedTx.transactionNumber}
                </span>
              </div>
              <div className="flex items-baseline justify-between gap-2">
                <span className="shrink-0 text-slate-600">Date:</span>
                <span className="text-right whitespace-nowrap tabular-nums">
                  {new Date().toLocaleDateString()}
                  {completedTx.transactionDateNp ? ` (${completedTx.transactionDateNp})` : ""}
                </span>
              </div>
              <div className="flex items-baseline justify-between gap-2">
                <span className="shrink-0 text-slate-600">Time:</span>
                <span className="text-right whitespace-nowrap tabular-nums">
                  {new Date().toLocaleTimeString()}
                </span>
              </div>
              <div className="flex items-baseline justify-between gap-2">
                <span className="shrink-0 text-slate-600">Order Type:</span>
                <span className="text-right font-bold whitespace-nowrap">
                  {completedTx.orderType || (completedTx.tableNumber ? "DINE_IN" : "TAKEAWAY")}
                </span>
              </div>
              <div className="flex items-baseline justify-between gap-2">
                <span className="shrink-0 text-slate-600">Table / Waiter:</span>
                <span className="min-w-0 text-right">
                  <span className="font-bold">{completedTx.tableNumber || "—"}</span>
                  {completedTx.waiter ? ` · ${completedTx.waiter}` : ""}
                </span>
              </div>
              {completedTx.tokenNumber && (
                <p className="my-0.5 rounded border border-slate-300 bg-slate-100 p-1 text-center text-xs font-black">
                  TOKEN #: {completedTx.tokenNumber}
                </p>
              )}
              {completedTx.orderType === "DELIVERY" && (
                <div className="my-0.5 space-y-0.5 rounded border border-slate-200 bg-slate-50 p-1">
                  <p>
                    Platform / Rider:{" "}
                    <span className="font-bold">
                      {completedTx.deliveryPartner || "In-House Rider"}
                    </span>
                  </p>
                  {completedTx.customerPhone && (
                    <p>
                      Customer Phone:{" "}
                      <span className="font-bold">{completedTx.customerPhone}</span>
                    </p>
                  )}
                  {completedTx.deliveryAddress && (
                    <p>
                      Drop Address:{" "}
                      <span className="font-bold">{completedTx.deliveryAddress}</span>
                    </p>
                  )}
                </div>
              )}
              {completedTx.customerName && completedTx.customerName !== "Walk-in Customer" && (
                <div className="flex items-baseline justify-between gap-2">
                  <span className="shrink-0 text-slate-600">Customer:</span>
                  <span className="min-w-0 text-right font-bold break-words">
                    {completedTx.customerName}
                  </span>
                </div>
              )}
              {completedTx.customerPanNumber && (
                <div className="flex items-baseline justify-between gap-2">
                  <span className="shrink-0 text-slate-600">Buyer PAN:</span>
                  <span className="text-right font-bold whitespace-nowrap tabular-nums">
                    {completedTx.customerPanNumber}
                  </span>
                </div>
              )}
            </div>

            {/* Line Items */}
            <div className="mb-2 space-y-1 border-b border-dashed border-slate-400 pb-2">
              <div className="flex justify-between gap-2 border-b border-slate-300 pb-1 text-[10px] font-bold">
                <span>QTY ITEM</span>
                <span className="shrink-0">AMOUNT</span>
              </div>
              {(completedTx.orderedLinesSnapshot ?? []).map((l: OrderLine, i: number) => {
                const effectivePrice = l.price + (l.modifierPrice || 0);
                const lineTotal = effectivePrice * l.qty;
                return (
                  <div key={i}>
                    <div className="flex items-baseline justify-between gap-2 font-semibold">
                      <span className="min-w-0 break-words">
                        {l.qty}x {l.name}
                      </span>
                      <span className="shrink-0 whitespace-nowrap tabular-nums">
                        Rs. {lineTotal.toFixed(2)}
                      </span>
                    </div>
                    {l.modifiers && (
                      <p className="pl-4 font-sans text-[9px] text-slate-600 italic">
                        ↳ {l.modifiers}
                      </p>
                    )}
                  </div>
                );
              })}
            </div>

            {/* Totals Breakdown */}
            <div className="mb-2 space-y-1 border-b border-dashed border-slate-400 pb-2 text-[11px]">
              <div className="flex justify-between gap-2">
                <span className="min-w-0">Subtotal:</span>
                <span className="shrink-0 whitespace-nowrap tabular-nums">
                  Rs. {(completedTx.subtotalAmount ?? rawSubtotal).toFixed(2)}
                </span>
              </div>
              {(completedTx.discountAmount ?? 0) > 0 && (
                <div className="flex justify-between gap-2 text-slate-700">
                  <span className="min-w-0">Discount ({completedTx.discountReason || "Special"}):</span>
                  <span className="shrink-0 whitespace-nowrap tabular-nums">
                    - Rs. {Number(completedTx.discountAmount).toFixed(2)}
                  </span>
                </div>
              )}
              {(completedTx.serviceChargeAmount ?? 0) > 0 && (
                <div className="flex justify-between gap-2">
                  <span className="min-w-0">Service Charge:</span>
                  <span className="shrink-0 whitespace-nowrap tabular-nums">
                    + Rs. {Number(completedTx.serviceChargeAmount).toFixed(2)}
                  </span>
                </div>
              )}
              {(completedTx.vatAmount ?? 0) > 0 ? (
                <div className="flex justify-between gap-2">
                  <span className="min-w-0">VAT (13%):</span>
                  <span className="shrink-0 whitespace-nowrap tabular-nums">
                    + Rs. {Number(completedTx.vatAmount).toFixed(2)}
                  </span>
                </div>
              ) : (
                <div className="flex justify-between gap-2 text-[10px] text-slate-500">
                  <span className="min-w-0">
                    Tax ({isCompanyVatRegistered ? "Zero-Rated / Exempt 0%" : "Non-VAT 0%"}):
                  </span>
                  <span className="shrink-0 whitespace-nowrap tabular-nums">Rs. 0.00</span>
                </div>
              )}
              {(completedTx.deliveryCharge ?? 0) > 0 && (
                <div className="flex justify-between gap-2">
                  <span className="min-w-0">Delivery Charge ({completedTx.deliveryPartner || "Rider"}):</span>
                  <span className="shrink-0 whitespace-nowrap tabular-nums">
                    + Rs. {Number(completedTx.deliveryCharge).toFixed(2)}
                  </span>
                </div>
              )}
              <div className="flex justify-between gap-2 border-t border-slate-300 pt-1 text-xs font-bold">
                <span className="min-w-0">GRAND TOTAL:</span>
                <span className="shrink-0 whitespace-nowrap tabular-nums">
                  Rs. {Number(completedTx.totalAmount ?? finalPayableTotal).toFixed(2)}
                </span>
              </div>
            </div>

            {/* Payment Details */}
            <div className="mb-2 space-y-1 border-b border-dashed border-slate-400 pb-2 text-[10px]">
              <div className="flex justify-between gap-2 font-semibold uppercase">
                <span>Payment Mode:</span>
                <span className="shrink-0 whitespace-nowrap">{completedTx.paymentMethod}</span>
              </div>
              {completedTx.paymentMethod === "CASH" && (
                <>
                  <div className="flex justify-between gap-2">
                    <span>Tendered:</span>
                    <span className="shrink-0 whitespace-nowrap tabular-nums">
                      Rs. {Number(completedTx.amountTendered).toFixed(2)}
                    </span>
                  </div>
                  <div className="flex justify-between gap-2">
                    <span>Change:</span>
                    <span className="shrink-0 whitespace-nowrap tabular-nums">
                      Rs. {Number(completedTx.changeAmount).toFixed(2)}
                    </span>
                  </div>
                </>
              )}
              {completedTx.paymentMethod === "ROOM_CHARGE" && (
                <p className="font-bold text-amber-800 print:text-black">
                  Charged to Room #{completedTx.roomNumber} ({completedTx.guestName || "Guest"})
                </p>
              )}
              {completedTx.paymentMethod === "DIGITAL_WALLET" && completedTx.paymentReference && (
                <p className="break-all">Ref: {completedTx.paymentReference}</p>
              )}
              {completedTx.paymentMethod === "SPLIT" && (
                <p className="break-words">{completedTx.splitPaymentDetails}</p>
              )}
            </div>

            <div className="pt-1 text-center text-[10px] text-slate-500">
              *** THANK YOU! PLEASE VISIT AGAIN ***
            </div>
          </>
        ) : null;

        return (
          <>
            <Dialog open={isReceiptDialogOpen} onOpenChange={setIsReceiptDialogOpen}>
              <DialogContent
                showCloseButton={false}
                className="flex flex-col w-[calc(100vw-1rem)] sm:w-full max-w-md sm:max-w-md max-h-[92dvh] sm:max-h-[85vh] p-0 gap-0 overflow-hidden overflow-x-hidden rounded-xl border-slate-700 bg-slate-900 text-slate-100"
              >
                <DialogHeader className="shrink-0 border-b border-slate-800 px-4 py-3 print:hidden">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex min-w-0 flex-1 items-center gap-2">
                      <CheckCircle2 className="h-5 w-5 shrink-0 text-emerald-400" />
                      <div className="min-w-0 flex-1 text-left">
                        <DialogTitle className="text-base font-semibold leading-snug text-slate-100">
                          Settlement Completed
                        </DialogTitle>
                        <DialogDescription className="truncate text-xs text-slate-400">
                          Printable 80mm customer tax invoice receipt.
                        </DialogDescription>
                      </div>
                    </div>
                    <DialogClose asChild>
                      <Button
                        type="button"
                        variant="ghost"
                        size="icon"
                        className="size-8 shrink-0 -mr-1 text-slate-400 hover:bg-slate-800 hover:text-white"
                        aria-label="Close"
                      >
                        <X className="size-4" />
                      </Button>
                    </DialogClose>
                  </div>
                </DialogHeader>

                <div className="min-h-0 flex-1 overflow-y-auto overflow-x-hidden px-4 py-3">
                  {receiptSlipContent && (
                    <div className="mx-auto w-full max-w-[320px] rounded-lg bg-white p-4 font-mono text-xs text-slate-950 shadow-inner">
                      {receiptSlipContent}
                    </div>
                  )}
                </div>

                <DialogFooter className="shrink-0 border-t border-slate-800 bg-slate-900 px-4 py-3 print:hidden flex flex-col-reverse sm:flex-row sm:justify-between gap-2">
                  <Button
                    type="button"
                    variant="outline"
                    onClick={() => {
                      setIsReceiptDialogOpen(false);
                      setCompletedTx(null);
                    }}
                    className="w-full sm:w-auto border-slate-700 bg-slate-800 font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
                  >
                    Done / Return
                  </Button>
                  <Button
                    type="button"
                    disabled={isPrinting || !completedTx}
                    className="w-full sm:w-auto bg-emerald-600 text-white hover:bg-emerald-700"
                    onClick={() => triggerPrint({ variant: "thermal-80mm", delayMs: 80 })}
                  >
                    <Printer className="mr-1.5 h-3.5 w-3.5" />
                    {isPrinting ? "Preparing Slip…" : "Print Invoice Slip"}
                  </Button>
                </DialogFooter>
              </DialogContent>
            </Dialog>

            <PrintPortal variant="thermal-80mm" enabled={isReceiptDialogOpen && !!completedTx}>
              {receiptSlipContent && (
                <div
                  id="thermal-receipt-print"
                  className="mx-auto w-[76mm] bg-white p-[4mm] font-mono text-xs text-black"
                >
                  {receiptSlipContent}
                </div>
              )}
            </PrintPortal>
          </>
        );
      })()}

      {/* Food Modifiers & Add-ons Dialog */}
      <Dialog open={isModifierDialogOpen} onOpenChange={setIsModifierDialogOpen}>
        <DialogContent className="max-h-[85vh] overflow-y-auto border-slate-700 bg-slate-900 text-slate-100 sm:max-w-lg">
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2">
              <SlidersHorizontal className="h-5 w-5 text-blue-400" />
              Customize:{" "}
              {customizingLineIndex != null ? orderLines[customizingLineIndex]?.name : ""}
            </DialogTitle>
            <DialogDescription className="text-slate-400">
              Select spice levels, cooking preparations, and billable add-ons.
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-4 py-2">
            {modifierPresets.map((group) => (
              <div key={group.groupName} className="space-y-1.5">
                <span className="text-xs font-semibold tracking-wider text-slate-300 uppercase">
                  {group.groupName} {group.multiple ? "(Multiple)" : "(Choose One)"}
                </span>
                <div className="flex flex-wrap gap-1.5">
                  {group.options.map((opt) => {
                    const formatted =
                      opt.priceDelta > 0 ? `${opt.name} (+Rs. ${opt.priceDelta})` : opt.name;
                    const isSelected = selectedModifierTags.includes(formatted);
                    return (
                      <button
                        key={opt.name}
                        type="button"
                        onClick={() => toggleModifierOption(opt, group.multiple)}
                        className={`rounded-md px-2.5 py-1 text-xs font-medium transition-all ${
                          isSelected
                            ? "bg-blue-600 text-white shadow-sm ring-1 ring-blue-400"
                            : "border border-slate-700 bg-slate-800 text-slate-300 hover:bg-slate-700"
                        }`}
                      >
                        {opt.name}
                        {opt.priceDelta > 0 && (
                          <span className="ml-1 text-[10px] font-bold text-emerald-300">
                            +Rs. {opt.priceDelta}
                          </span>
                        )}
                      </button>
                    );
                  })}
                </div>
              </div>
            ))}

            <div className="space-y-1.5 border-t border-slate-800 pt-2">
              <Label className="text-xs text-slate-300">Custom Kitchen Note / Instruction</Label>
              <Input
                value={customInstruction}
                onChange={(e) => setCustomInstruction(e.target.value)}
                placeholder="e.g. Pack extra chutney, crispier crust, no salt..."
                className="h-8 border-slate-700 bg-slate-800 text-xs text-slate-100"
              />
            </div>
          </div>
          <DialogFooter>
            <Button
              type="button"
              variant="outline"
              onClick={() => setIsModifierDialogOpen(false)}
              className="border-slate-700 bg-slate-800 font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
            >
              Cancel
            </Button>
            <Button
              type="button"
              onClick={handleApplyModifiers}
              className="bg-blue-600 hover:bg-blue-700"
            >
              Apply Modifiers
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Printable Thermal KOT Ticket Dialog */}
      <Dialog open={isTicketDialogOpen} onOpenChange={setIsTicketDialogOpen}>
        <DialogContent className="border-slate-700 bg-slate-900 text-slate-100 sm:max-w-md">
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2">
              <Printer className="h-5 w-5 text-amber-400" />
              Kitchen Order Ticket (KOT)
            </DialogTitle>
            <DialogDescription className="text-slate-400">
              Printable 80mm thermal receipt slip for kitchen & bar preparation.
            </DialogDescription>
          </DialogHeader>

          {loadingTicket || !currentTicket ? (
            <p className="py-8 text-center text-xs text-slate-400">Loading KOT ticket…</p>
          ) : (
            <div className="rounded-lg bg-white p-4 font-mono text-xs text-slate-950 shadow-inner">
              <div className="mb-2 border-b border-dashed border-slate-400 pb-2 text-center">
                <h3 className="text-sm font-bold tracking-wider uppercase">
                  {selectedCompany?.name || "RESTAURANT KITCHEN"}
                </h3>
                <p className="text-[11px] font-semibold text-slate-700">
                  *** KITCHEN ORDER TICKET ***
                </p>
                <p className="text-[10px] text-slate-500">
                  {currentTicket.orderType} · Course {currentTicket.course}
                </p>
              </div>

              <div className="mb-2 grid grid-cols-2 gap-1 border-b border-dashed border-slate-400 pb-2 text-[11px]">
                <p>
                  KOT #: <span className="font-bold">{currentTicket.kotNumber}</span>
                </p>
                <p>
                  Table:{" "}
                  <span className="font-bold">
                    {currentTicket.tableNumber || currentTicket.orderType || "Takeaway"}
                  </span>
                </p>
                <p>
                  Waiter: <span>{currentTicket.waiter || "—"}</span>
                </p>
                <p>
                  Time: <span>{new Date(currentTicket.firedAt).toLocaleTimeString()}</span>
                </p>
                {currentTicket.tokenNumber && (
                  <p className="col-span-2 my-0.5 rounded border border-slate-300 bg-slate-100 p-1 text-center text-xs font-black">
                    TOKEN #: {currentTicket.tokenNumber}
                  </p>
                )}
                {currentTicket.deliveryPartner && (
                  <p className="col-span-2">
                    Delivery: <span className="font-bold">{currentTicket.deliveryPartner}</span>{" "}
                    {currentTicket.customerPhone ? `(${currentTicket.customerPhone})` : ""}
                  </p>
                )}
                {currentTicket.section && (
                  <p className="col-span-2">
                    Section: <span>{currentTicket.section}</span>
                  </p>
                )}
              </div>

              <div className="mb-2 space-y-1.5 border-b border-dashed border-slate-400 pb-2">
                <div className="flex justify-between border-b border-slate-300 pb-1 text-[11px] font-bold">
                  <span>QTY ITEM</span>
                  <span>STATION</span>
                </div>
                {currentTicket.lines.map((l, i) => (
                  <div key={i}>
                    <div className="flex justify-between font-semibold">
                      <span>
                        {l.quantity}x {l.itemName}
                      </span>
                      <span className="text-[10px] font-normal">[{l.station || "KITCHEN"}]</span>
                    </div>
                    {l.modifiers && (
                      <p className="pl-4 font-sans text-[10px] text-slate-600 italic">
                        ↳ {l.modifiers}
                      </p>
                    )}
                    {l.notes && (
                      <p className="pl-4 font-sans text-[10px] text-slate-600 italic">
                        ↳ Note: {l.notes}
                      </p>
                    )}
                  </div>
                ))}
              </div>

              {currentTicket.notes && (
                <div className="mb-2 border-b border-dashed border-slate-400 pb-1 text-[10px] text-slate-700 italic">
                  Special Instructions: {currentTicket.notes}
                </div>
              )}

              <div className="pt-1 text-center text-[10px] text-slate-500">
                -- Print Time: {new Date().toLocaleTimeString()} --
              </div>
            </div>
          )}

          <DialogFooter className="flex items-center justify-between">
            <Button
              type="button"
              variant="outline"
              onClick={() => setIsTicketDialogOpen(false)}
              className="border-slate-700 bg-slate-800 font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
            >
              Close
            </Button>
            <Button
              type="button"
              className="bg-emerald-600 hover:bg-emerald-700"
              onClick={() => window.print()}
            >
              <Printer className="mr-1.5 h-3.5 w-3.5" />
              Print Ticket
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Table Create / Edit Dialog */}
      <Dialog open={isTableModalOpen} onOpenChange={setIsTableModalOpen}>
        <DialogContent className="border-slate-700 bg-slate-900 text-slate-100 sm:max-w-md">
          <form onSubmit={handleSaveTable}>
            <DialogHeader>
              <DialogTitle>
                {editingTableId != null ? "Edit Table" : "Add Restaurant Table"}
              </DialogTitle>
              <DialogDescription className="text-slate-400">
                Configure table seating capacity, identifier and floor location.
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-4 py-4 text-sm">
              <div className="space-y-2">
                <Label htmlFor="tableNumber">Table Number / Code *</Label>
                <Input
                  id="tableNumber"
                  value={tableForm.tableNumber}
                  onChange={(e) => setTableForm({ ...tableForm, tableNumber: e.target.value })}
                  placeholder="e.g. T-1, Cabin-1, Balcony-1"
                  required
                  className="border-slate-700 bg-slate-800 text-slate-100"
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="capacity">Seating Capacity (Guests) *</Label>
                <Input
                  id="capacity"
                  type="number"
                  min={1}
                  max={50}
                  value={tableForm.capacity}
                  onChange={(e) =>
                    setTableForm({ ...tableForm, capacity: Number(e.target.value) || 2 })
                  }
                  required
                  className="border-slate-700 bg-slate-800 text-slate-100"
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="section">Section / Floor Layout</Label>
                <Input
                  id="section"
                  value={tableForm.section}
                  onChange={(e) => setTableForm({ ...tableForm, section: e.target.value })}
                  placeholder="e.g. Main Floor, Garden & Balcony, Rooftop, VIP Cabin"
                  className="border-slate-700 bg-slate-800 text-slate-100"
                />
              </div>
            </div>
            <DialogFooter>
              <Button
                type="button"
                variant="outline"
                onClick={() => setIsTableModalOpen(false)}
                className="border-slate-700 bg-slate-800 font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
              >
                Cancel
              </Button>
              <Button
                type="submit"
                disabled={savingTable}
                className="bg-blue-600 hover:bg-blue-700"
              >
                {savingTable ? "Saving…" : "Save Table"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* Table Transfer Dialog */}
      <Dialog open={isTransferOpen} onOpenChange={setIsTransferOpen}>
        <DialogContent className="border-slate-700 bg-slate-900 text-slate-100 sm:max-w-md">
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2">
              <ArrowRightLeft className="h-5 w-5 text-blue-400" />
              Transfer Table {selectedTable?.tableNumber}
            </DialogTitle>
            <DialogDescription className="text-slate-400">
              Move all active kitchen orders and guests from Table {selectedTable?.tableNumber} to
              an available table.
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-4 py-4 text-sm">
            <div className="space-y-2">
              <Label>Select Destination Available Table</Label>
              <Select value={targetTransferTableId} onValueChange={setTargetTransferTableId}>
                <SelectTrigger className="border-slate-700 bg-slate-800 text-slate-100">
                  <SelectValue placeholder="Choose a free table…" />
                </SelectTrigger>
                <SelectContent>
                  {tables
                    .filter((t) => t.id !== selectedTable?.id && t.status === "FREE")
                    .map((t) => (
                      <SelectItem key={t.id} value={String(t.id)}>
                        {t.tableNumber} ({t.capacity} seats - {t.section || "Main Floor"})
                      </SelectItem>
                    ))}
                </SelectContent>
              </Select>
            </div>
          </div>
          <DialogFooter>
            <Button
              type="button"
              variant="outline"
              onClick={() => setIsTransferOpen(false)}
              className="border-slate-700 bg-slate-800 font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
            >
              Cancel
            </Button>
            <Button
              type="button"
              disabled={!targetTransferTableId || transferring}
              onClick={handleTransferTable}
              className="bg-blue-600 hover:bg-blue-700"
            >
              {transferring ? "Transferring…" : "Confirm Shift"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Table Merge Dialog */}
      <Dialog open={isMergeOpen} onOpenChange={setIsMergeOpen}>
        <DialogContent className="border-slate-700 bg-slate-900 text-slate-100 sm:max-w-md">
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2">
              <Merge className="h-5 w-5 text-purple-400" />
              Merge Table {selectedTable?.tableNumber}
            </DialogTitle>
            <DialogDescription className="text-slate-400">
              Combine orders from Table {selectedTable?.tableNumber} into another occupied table.
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-4 py-4 text-sm">
            <div className="space-y-2">
              <Label>Select Target Table to Merge Into</Label>
              <Select value={targetMergeTableId} onValueChange={setTargetMergeTableId}>
                <SelectTrigger className="border-slate-700 bg-slate-800 text-slate-100">
                  <SelectValue placeholder="Choose target table…" />
                </SelectTrigger>
                <SelectContent>
                  {tables
                    .filter((t) => t.id !== selectedTable?.id && t.status !== "FREE")
                    .map((t) => (
                      <SelectItem key={t.id} value={String(t.id)}>
                        {t.tableNumber} ({statusLabel(t.status)} - {t.section || "Main Floor"})
                      </SelectItem>
                    ))}
                </SelectContent>
              </Select>
            </div>
          </div>
          <DialogFooter>
            <Button
              type="button"
              variant="outline"
              onClick={() => setIsMergeOpen(false)}
              className="border-slate-700 bg-slate-800 font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
            >
              Cancel
            </Button>
            <Button
              type="button"
              disabled={!targetMergeTableId || merging}
              onClick={handleMergeTable}
              className="bg-purple-600 hover:bg-purple-700"
            >
              {merging ? "Merging…" : "Confirm Merge"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Open POS Register Session Dialog */}
      <Dialog open={isSessionModalOpen} onOpenChange={setIsSessionModalOpen}>
        <DialogContent className="border-slate-700 bg-slate-900 text-slate-100 sm:max-w-md">
          <form onSubmit={handleOpenSessionSubmit}>
            <DialogHeader>
              <DialogTitle className="flex items-center gap-2">
                <DoorOpen className="h-5 w-5 text-amber-400" />
                Open POS Register Shift
              </DialogTitle>
              <DialogDescription className="text-slate-400">
                Select your billing register counter and declare opening cash float to enable
                checkout.
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-4 py-4 text-sm">
              <div className="space-y-2">
                <Label>Select Billing Register *</Label>
                <Select value={sessionRegisterId} onValueChange={setSessionRegisterId}>
                  <SelectTrigger className="border-slate-700 bg-slate-800 text-slate-100">
                    <SelectValue placeholder="Choose counter register…" />
                  </SelectTrigger>
                  <SelectContent className="border-slate-700 bg-slate-900 text-slate-100">
                    {(registersData?.content ?? []).map((r) => {
                      const existingId = r.activeSessionId ?? r.currentSessionId;
                      return (
                        <SelectItem key={r.id} value={String(r.id)}>
                          {r.registerName} ({r.registerCode})
                          {existingId ? ` — Open: Session #${existingId}` : ""}
                        </SelectItem>
                      );
                    })}
                  </SelectContent>
                </Select>
              </div>

              {selectedShiftRegister && hasRegisterSessionConflict && (
                <div className="space-y-3 rounded-lg border border-amber-500/50 bg-amber-950/40 p-3 text-xs text-amber-100">
                  <div className="flex items-start gap-2">
                    <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-400" />
                    <div className="space-y-1">
                      <p className="font-semibold text-amber-200">
                        Register{" "}
                        <span className="font-mono">{selectedShiftRegister.registerCode}</span> already
                        has Session #{conflictSessionId}
                        {conflictSessionNumber ? ` (${conflictSessionNumber})` : ""} open (opened by{" "}
                        <span className="font-semibold">
                          {conflictOpenedByName || "another cashier"}
                        </span>
                        ).
                      </p>
                      {!canManageExistingSessions && (
                        <p className="text-[11px] leading-relaxed text-amber-200/80">
                          Please select another free register or ask a manager to close the open
                          shift.
                        </p>
                      )}
                    </div>
                  </div>

                  {canManageExistingSessions && (
                    <div className="flex flex-col gap-2 pt-1">
                      <Button
                        type="button"
                        size="sm"
                        disabled={isClosingExistingSession || isOpeningSession}
                        onClick={handleCloseExistingAndOpenNew}
                        className="h-8 w-full justify-center bg-amber-600 text-xs font-semibold text-white hover:bg-amber-700"
                      >
                        {isClosingExistingSession
                          ? "Closing Existing & Opening New…"
                          : "Close Existing Session & Open New"}
                      </Button>
                      <div className="flex items-center gap-2">
                        <Button
                          type="button"
                          size="sm"
                          variant="outline"
                          disabled={isClosingExistingSession || isOpeningSession}
                          onClick={handleUseExistingSession}
                          className="h-8 flex-1 border-emerald-500/50 bg-emerald-950/40 text-xs font-medium text-emerald-200 hover:bg-emerald-900/50 hover:text-white"
                        >
                          Use Existing Session
                        </Button>
                        <Button
                          type="button"
                          size="sm"
                          variant="outline"
                          asChild
                          className="h-8 border-slate-700 bg-slate-800 text-xs text-slate-200 hover:bg-slate-700 hover:text-white"
                        >
                          <Link href="/pos/sessions" onClick={() => setIsSessionModalOpen(false)}>
                            POS → Sessions
                            <ExternalLink className="ml-1.5 h-3 w-3" />
                          </Link>
                        </Button>
                      </div>
                    </div>
                  )}
                </div>
              )}

              <div className="space-y-2">
                <Label htmlFor="openingCash">Opening Cash Drawer Float (Rs.)</Label>
                <Input
                  id="openingCash"
                  type="number"
                  min={0}
                  value={openingCashAmount}
                  onChange={(e) => setOpeningCashAmount(e.target.value)}
                  placeholder="0"
                  className="border-slate-700 bg-slate-800 font-mono text-slate-100"
                />
              </div>
            </div>
            <DialogFooter>
              <Button
                type="button"
                variant="outline"
                onClick={() => setIsSessionModalOpen(false)}
                className="border-slate-700 bg-slate-800 font-medium text-slate-200 hover:bg-slate-700 hover:text-white"
              >
                Cancel
              </Button>
              <Button
                type="submit"
                disabled={
                  !sessionRegisterId ||
                  isOpeningSession ||
                  isClosingExistingSession ||
                  isCheckingRegisterSession ||
                  hasRegisterSessionConflict
                }
                className="bg-emerald-600 hover:bg-emerald-700"
              >
                {isOpeningSession ? "Opening…" : "Start Shift & Enable Billing"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* POS Session Close & Cash Drawer Reconciliation Modal */}
      <SessionCloseModal
        open={isCloseSessionOpen}
        onOpenChange={setIsCloseSessionOpen}
        session={session}
        onClosed={() => {
          setAdoptedSession(null);
          setIsCloseSessionOpen(false);
          void refetchSessions();
          void refetchRegisters();
        }}
      />
    </div>
  );
}
