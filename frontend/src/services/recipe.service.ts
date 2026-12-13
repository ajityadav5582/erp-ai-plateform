import { api } from "./api";

/**
 * Mirrors the backend `RecipeLineDto` record.
 */
export interface RecipeLine {
  id: number;
  lineNumber: number;
  ingredientItemId: number;
  ingredientItemSku: string;
  ingredientItemName: string;
  netQty: number;
  uomId: number;
  uomCode: string;
  uomName: string;
  wastagePct: number;
  sortOrder: number;
  notes: string | null;
}

/**
 * Mirrors the backend `RecipeDto` record.
 */
export interface Recipe {
  id: number;
  tenantId: number;
  companyId: number;
  finishedItemId: number;
  finishedItemSku: string;
  finishedItemName: string;
  code: string;
  name: string;
  yieldQty: number;
  yieldUomId: number;
  yieldUomCode: string;
  versionNo: number;
  isActive: boolean;
  notes: string | null;
  lines: RecipeLine[];
}

/**
 * Mirrors the backend `ExplodedIngredientDto` record.
 */
export interface ExplodedIngredient {
  recipeId: number;
  finishedItemId: number;
  ingredientItemId: number;
  ingredientItemSku: string;
  ingredientItemName: string;
  quantity: number;
  baseUnitId: number;
  baseUnitCode: string;
  rawRecipeQty: number;
  recipeUnitId: number;
  wastagePct: number;
}

/**
 * Request payload for saving a recipe (matches backend `SaveRecipeRequest`).
 */
export interface SaveRecipeRequest {
  finishedItemId: number;
  code: string;
  name: string;
  yieldQty: number;
  yieldUomId: number;
  notes?: string;
  lines: SaveRecipeLineRequest[];
}

export interface SaveRecipeLineRequest {
  ingredientItemId: number;
  netQty: number;
  uomId: number;
  wastagePct: number;
  sortOrder: number;
  notes?: string;
}

export const recipeApi = api.injectEndpoints({
  endpoints: (build) => ({
    getRecipeByItem: build.query<Recipe | null, number>({
      query: (finishedItemId) => ({
        url: `/inventory/recipes/by-item/${finishedItemId}`,
        method: "GET",
      }),
      providesTags: (_result, _error, finishedItemId) => [
        { type: "Item", id: `recipe-${finishedItemId}` },
      ],
    }),

    explodeRecipe: build.query<ExplodedIngredient[], { finishedItemId: number; qty: number }>({
      query: ({ finishedItemId, qty }) => ({
        url: `/inventory/recipes/by-item/${finishedItemId}/explode`,
        method: "GET",
        params: { qty },
      }),
      providesTags: (_result, _error, { finishedItemId }) => [
        { type: "Item", id: `recipe-explode-${finishedItemId}` },
      ],
    }),

    saveRecipe: build.mutation<Recipe, SaveRecipeRequest>({
      query: (body) => ({
        url: `/inventory/recipes/by-item/${body.finishedItemId}`,
        method: "PUT",
        data: body,
      }),
      invalidatesTags: (_result, _error, { finishedItemId }) => [
        { type: "Item", id: `recipe-${finishedItemId}` },
        { type: "Item", id: `recipe-explode-${finishedItemId}` },
        "Item",
      ],
    }),
  }),
});

export const {
  useGetRecipeByItemQuery,
  useExplodeRecipeQuery,
  useSaveRecipeMutation,
} = recipeApi;