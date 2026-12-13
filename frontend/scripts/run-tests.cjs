const { execFileSync } = require("node:child_process");
const fs = require("node:fs");
const Module = require("node:module");
const path = require("node:path");
const { describe, it } = require("node:test");

const frontendRoot = path.resolve(__dirname, "..");
const outDir = path.join(frontendRoot, ".tmp-tests");
const srcRoot = path.join(outDir, "src");

fs.rmSync(outDir, { recursive: true, force: true });

try {
  execFileSync(
    process.execPath,
    [path.join(frontendRoot, "node_modules", "typescript", "bin", "tsc"), "-p", "tsconfig.test.json"],
    { cwd: frontendRoot, stdio: "inherit" }
  );

  // Override parent `"type": "module"` so compiled CommonJS `.js` files load via require().
  fs.writeFileSync(path.join(outDir, "package.json"), JSON.stringify({ type: "commonjs" }) + "\n");

  // Map `@/` alias imports in compiled tests back into `.tmp-tests/src/`.
  const originalResolve = Module._resolveFilename;
  Module._resolveFilename = function (request, parent, isMain, options) {
    if (typeof request === "string" && request.startsWith("@/")) {
      const remapped = path.join(srcRoot, request.slice(2));
      return originalResolve.call(this, remapped, parent, isMain, options);
    }
    return originalResolve.call(this, request, parent, isMain, options);
  };

  describe("Frontend Unit Tests", () => {
    it("branch auto-selection rules pass", () => {
      require(path.join(srcRoot, "store/slices/branch-selection.test.js"));
    });

    it("POS capability flags pass", () => {
      const { runPosCapabilityTests } = require(path.join(srcRoot, "config/pos-capabilities.test.js"));
      runPosCapabilityTests();
    });

    it("POS cart normalization rules pass", () => {
      const { runPosCartRuleTests } = require(path.join(srcRoot, "lib/pos-cart-rules.test.js"));
      runPosCartRuleTests();
    });

    it("API error handler extracts messages, codes, and network states", () => {
      const { runErrorHandlerTests } = require(path.join(srcRoot, "services/error-handler.test.js"));
      runErrorHandlerTests();
    });

    it("documentNumber helpers parse, format, and convert Nepali digits", () => {
      const { runDocumentNumberTests } = require(path.join(srcRoot, "utils/documentNumber.test.js"));
      runDocumentNumberTests();
    });

    it("Axios interceptors inject auth/company/fiscal/branch headers and refresh on 401", async () => {
      const { runInterceptorTests } = require(path.join(srcRoot, "services/interceptors.test.js"));
      await runInterceptorTests();
    });
  });
} finally {
  process.on("exit", () => {
    fs.rmSync(outDir, { recursive: true, force: true });
  });
}
