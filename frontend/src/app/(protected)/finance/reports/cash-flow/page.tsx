import { redirect } from "next/navigation";

export default function CashFlowReportPage() {
  redirect("/finance/reports?tab=cash-flow");
}

