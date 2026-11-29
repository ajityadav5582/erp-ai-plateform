import { type ItemType } from "@/services/item.service";

export interface ItemFieldVisibility {
  // Industry Classification
  isRestaurantOrFood: boolean;
  isPharmacy: boolean;
  isRetailOrGrocery: boolean;
  isElectronics: boolean;
  isServiceCompany: boolean;
  modeBadgeText: string;

  // Conditional Field Groups
  showSecondaryBarcodes: boolean;
  showRackLocation: boolean;
  showPharmaCompliance: boolean;       // DDA generic name & Rx prescription
  showElectronicsTracking: boolean;    // Serial/IMEI tracking & Warranty months
  showBOMCapabilities: boolean;        // Recipe component / Manufactured output
  showPhysicalInventory: boolean;      // Warehouse stock, ledger balance, reorder limits
  showBatchTracking: boolean;          // Batch / Lot numbers
  showExpiryTracking: boolean;         // Expiry date tracking
  showPricingMrp: boolean;              // Maximum Retail Price & Consumer Protection Act
  showWholesaleAndFloor: boolean;      // Wholesale price & Minimum price floor
  showSecondaryPackaging: boolean;     // Secondary packaging unit & conversion factor
}

export function getItemFieldVisibility(
  businessType?: string | null,
  itemType: ItemType = "GOODS",
  isInventoryTracked: boolean = true,
  isBatchTracked: boolean = false
): ItemFieldVisibility {
  const normType = (businessType ?? "").toUpperCase().trim();

  const isRestaurantOrFood =
    normType === "RESTAURANT" ||
    normType === "CAFE" ||
    normType === "HOTEL" ||
    normType === "SWEETS_RETAIL";

  const isPharmacy = normType === "PHARMACY";

  const isRetailOrGrocery =
    normType === "GENERAL_RETAIL" ||
    normType === "GROCERY" ||
    normType === "HARDWARE" ||
    normType === "SANITARY" ||
    normType === "CLOTHING";

  const isElectronics = normType === "ELECTRONICS" || normType === "MOBILE";
  const isServiceCompany = normType === "SERVICES";

  const isServiceItem = itemType === "SERVICE";
  const showPhysicalInventory = !isServiceItem && isInventoryTracked;

  let modeBadgeText = "Standard Mode";
  if (isRestaurantOrFood) modeBadgeText = "🍽️ Restaurant & F&B Mode";
  else if (isPharmacy) modeBadgeText = "💊 Pharmacy & Healthcare Mode";
  else if (isRetailOrGrocery) modeBadgeText = "🛒 Retail & Grocery Mode";
  else if (isElectronics) modeBadgeText = "📱 Electronics & Mobile Mode";
  else if (isServiceCompany) modeBadgeText = "⚡ Services & Consulting Mode";

  return {
    isRestaurantOrFood,
    isPharmacy,
    isRetailOrGrocery,
    isElectronics,
    isServiceCompany,
    modeBadgeText,

    // Secondary barcodes (Carton/Pack/Supplier) are key for Retail, Pharmacy, Electronics
    showSecondaryBarcodes: !isServiceItem && (isRetailOrGrocery || isPharmacy || isElectronics),

    // Rack / Shelf location is valuable in Pharmacy, Grocery, Retail warehouses
    showRackLocation: !isServiceItem && (isPharmacy || isRetailOrGrocery || isElectronics),

    // DDA Generic Name & Rx prescription strictly restricted to Pharmacy
    showPharmaCompliance: isPharmacy,

    // Serial / IMEI and Warranty strictly for Electronics / Mobile
    showElectronicsTracking: !isServiceItem && isElectronics,

    // BOM / Recipe capabilities for F&B (Recipes / Kitchen output) or Manufacturing
    showBOMCapabilities:
      !isServiceItem &&
      (isRestaurantOrFood ||
        normType === "MANUFACTURING" ||
        itemType === "RAW_MATERIAL" ||
        itemType === "FINISHED_GOODS" ||
        itemType === "SEMI_FINISHED"),

    // Physical inventory disabled for services
    showPhysicalInventory: !isServiceItem,

    // Batch tracking: Relevant for Pharmacy (mandatory) or perishable F&B/Grocery
    showBatchTracking: showPhysicalInventory && (isPharmacy || isRestaurantOrFood || isRetailOrGrocery),

    // Expiry tracking requires batch tracking and physical inventory
    showExpiryTracking: showPhysicalInventory && isBatchTracked && (isPharmacy || isRestaurantOrFood || isRetailOrGrocery),

    // MRP is legally mandated in Retail, Grocery, Pharmacy, Electronics
    showPricingMrp: !isServiceItem && (isRetailOrGrocery || isPharmacy || isElectronics),

    // Wholesale & minimum selling floor for Trading / Retail / Distribution
    showWholesaleAndFloor: !isServiceItem && (isRetailOrGrocery || isPharmacy || isElectronics || normType === "OTHER"),

    // Secondary packaging (Strip/Box, Pack/Carton)
    showSecondaryPackaging: !isServiceItem && (isRetailOrGrocery || isPharmacy || isElectronics || isRestaurantOrFood),
  };
}

