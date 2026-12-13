import assert from "node:assert/strict";
import {
  formatDocumentNumber,
  formatIrdDocumentNumber,
  isValidDocumentNumber,
  parseDocumentNumber,
  toNepaliDigits,
} from "./documentNumber";

export function runDocumentNumberTests(): void {
  const ird = parseDocumentNumber("POS000042-HO-083/84");
  assert.deepEqual(ird, {
    prefix: "POS",
    number: 42,
    branchCode: "HO",
    fiscalYear: "083/84",
    raw: "POS000042-HO-083/84",
  });

  const simple = parseDocumentNumber("SO-000123");
  assert.deepEqual(simple, {
    prefix: "SO-",
    number: 123,
    raw: "SO-000123",
  });

  assert.equal(parseDocumentNumber(null), null);
  assert.equal(isValidDocumentNumber("POS000042-HO-083/84"), true);
  assert.equal(isValidDocumentNumber("invalid"), false);

  assert.equal(formatDocumentNumber("PO-", 7), "PO-000007");
  assert.equal(formatIrdDocumentNumber("POS", 15, "ktm", "083/84"), "POS000015-KTM-083/84");
  assert.equal(toNepaliDigits("2083/01/15"), "२०८३/०१/१५");
}
