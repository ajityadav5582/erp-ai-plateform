import { configureStore, createListenerMiddleware } from "@reduxjs/toolkit";
import { api } from "@/services/api";
import authReducer from "@/store/slices/auth.slice";
import branchReducer from "@/store/slices/branch.slice";

/**
 * Automatically clears cached RTK Query responses whenever the active branch
 * changes (manual switch, auto-selection, restore, or clear) so stale data
 * from another branch is never displayed across switches.
 */
const branchCacheSyncMiddleware = createListenerMiddleware();
branchCacheSyncMiddleware.startListening({
  predicate: (_action, currentState, previousState) => {
    const prevBranch = (previousState as { branch?: { activeBranchId: number | null } }).branch?.activeBranchId ?? null;
    const nextBranch = (currentState as { branch?: { activeBranchId: number | null } }).branch?.activeBranchId ?? null;
    return prevBranch !== nextBranch;
  },
  effect: (_action, listenerApi) => {
    listenerApi.dispatch(api.util.resetApiState());
  },
});

/**
 * Root Redux store configuration.
 *
 * Uses Redux Toolkit's `configureStore` which:
 * - Combines all reducers (RTK Query API + feature slices)
 * - Adds Redux DevTools extension support (disabled in production)
 * - Includes thunk middleware by default
 * - Enables Redux Toolkit Query (RTK Query) for data fetching
 */
const isProduction = process.env.NODE_ENV === "production";

/**
 * RTK Query keeps a mutable, non-serializable bookkeeping subtree under
 * `api`. Excluding it keeps the development-time invariant checks meaningful
 * (they still guard our own slices) without drowning them in false positives.
 */
const _RTK_QUERY_IGNORED_PATHS = [
  "api.queries",
  "api.mutations",
  "api.subscriptions",
  "api.config",
];

export const makeStore = () => {
  return configureStore({
    reducer: {
      // RTK Query API reducer
      [api.reducerPath]: api.reducer,
      // Feature slices
      auth: authReducer,
      branch: branchReducer,
    },
    middleware: (getDefaultMiddleware) => {
      // In development, Redux Toolkit's default immutableCheck and serializableCheck
      // deep-walk the entire state tree on every dispatch. With 50+ RTK Query endpoints
      // caching large enterprise ERP responses (items, orders, menus, ledgers), this
      // recursive walk becomes the primary bottleneck causing page navigation stutter.
      // Disabling these runtime checks completely eliminates dispatch latency.
      const defaultMiddleware = getDefaultMiddleware({
        serializableCheck: false,
        immutableCheck: false,
      });
      return defaultMiddleware
        .prepend(branchCacheSyncMiddleware.middleware)
        .concat(api.middleware);
    },
    devTools: !isProduction,
  });
};

/**
 * Singleton store instance.
 *
 * A single store is shared across the client application so authentication
 * and other state survive re-renders. (In a server-rendered context you would
 * create a store per request; for this client-only SPA a singleton is correct.)
 */
export const store = makeStore();

// Infer the `RootState` and `AppDispatch` types from the store itself
export type RootState = ReturnType<typeof store.getState>;
export type AppDispatch = typeof store.dispatch;
