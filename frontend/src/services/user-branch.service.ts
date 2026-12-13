import { api } from "./api";

export interface UserBranchResponse {
  userBranchId: string;
  userId: number;
  username: string;
  branchId: number;
  branchCode: string;
  branchName: string;
  isPrimary: boolean;
  assignedBy: string;
  assignedAt: string;
}

export interface UserBranchListResponse {
  assignments: UserBranchResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface AssignBranchRequest {
  userId: number;
  branchId: number;
  isPrimary?: boolean;
}

export const userBranchApi = api.injectEndpoints({
  endpoints: (build) => ({
    getUserBranches: build.query<UserBranchListResponse, { userId: number; page?: number; size?: number }>({
      query: ({ userId, page = 0, size = 100 }) => ({
        url: `/identity/user-branches/user/${userId}`,
        method: "GET",
        params: { page, size },
      }),
      providesTags: (_result, _error, { userId }) => [{ type: "UserBranch", id: userId }],
    }),

    assignUserBranch: build.mutation<UserBranchResponse, AssignBranchRequest>({
      query: (body) => ({
        url: "/identity/user-branches/assign",
        method: "POST",
        data: body,
      }),
      invalidatesTags: (_result, _error, { userId }) => [{ type: "UserBranch", id: userId }, "UserBranch"],
    }),

    removeUserBranch: build.mutation<void, string>({
      query: (userBranchId) => ({
        url: `/identity/user-branches/${userBranchId}`,
        method: "DELETE",
      }),
      invalidatesTags: ["UserBranch"],
    }),
  }),
});

export const {
  useGetUserBranchesQuery,
  useAssignUserBranchMutation,
  useRemoveUserBranchMutation,
} = userBranchApi;
