import assert from "node:assert/strict";
import {
  getApiErrorCode,
  getApiErrorMessage,
  getApiFieldErrors,
  isApiErrorCode,
  isNetworkError,
} from "./error-handler";

export function runErrorHandlerTests(): void {
  // 1. Backend message always wins when non-blank
  assert.equal(
    getApiErrorMessage({
      status: 422,
      data: { code: "INSUFFICIENT_STOCK", message: "Insufficient stock for item SKU-1 at MAIN" },
    }),
    "Insufficient stock for item SKU-1 at MAIN"
  );

  // 2. Falls back to mapped backend error code when message omitted
  assert.equal(
    getApiErrorMessage({ status: 401, data: { code: "INVALID_CREDENTIALS" } }),
    "Invalid username or password. Please check your credentials and try again."
  );

  // 3. Falls back to HTTP status when neither message nor known code exists
  assert.equal(
    getApiErrorMessage({ status: 403, data: { code: "CUSTOM_UNKNOWN" } }),
    "You do not have permission to perform this action."
  );

  // 4. Extracts network and timeout errors cleanly
  assert.match(getApiErrorMessage({ error: "Network Error" }), /Unable to connect/i);
  assert.match(getApiErrorMessage({ message: "timeout of 30000ms exceeded" }), /timed out/i);
  assert.equal(isNetworkError(new Error("Network Error")), true);
  assert.equal(isNetworkError({ message: "Validation failed" }), false);

  // 5. Extracts code & fieldErrors
  const err = {
    data: {
      code: "VALIDATION_ERROR",
      fieldErrors: { sellerPan: "Seller PAN must be 9 digits" },
    },
  };
  assert.equal(getApiErrorCode(err), "VALIDATION_ERROR");
  assert.equal(isApiErrorCode(err, "VALIDATION_ERROR"), true);
  assert.deepEqual(getApiFieldErrors(err), { sellerPan: "Seller PAN must be 9 digits" });
}
