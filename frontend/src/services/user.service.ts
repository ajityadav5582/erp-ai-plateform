import { api } from "./api";
import type { PageResponse } from "@/types/api";

export type UserStatus =
  | "ACTIVE"
  | "INACTIVE"
  | "LOCKED"
  | "PENDING_ACTIVATION"
  | "ARCHIVED";

export interface UserRoleResponse {
  id: number;
  userId: number;
  roleId: number;
  roleName: string;
  roleCode: string;
  assignedBy?: string | null;
  assignedAt?: string | null;
  expiresAt?: string | null;
  isPrimaryRole: boolean;
  active: boolean;
}

export interface UserListResponse {
  id: number;
  userId: number;
  username: string;
  email: string;
  fullName: string;
  status: UserStatus;
  roleId?: number | null;
  roleName?: string | null;
  roleCode?: string | null;
  branchId?: number | null;
  departmentId?: number | null;
  lastLoginAt?: string | null;
  createdAt?: string | null;
  roles?: UserRoleResponse[];
}

export interface User {
  id: number;
  userId: number;
  tenantId: number;
  username: string;
  email: string;
  firstName: string;
  lastName: string;
  fullName: string;
  phoneNumber?: string | null;
  roleId?: number | null;
  roleName?: string | null;
  roleCode?: string | null;
  profileImageUrl?: string | null;
  status: UserStatus;
  branchId?: number | null;
  departmentId?: number | null;
  lastLoginAt?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
  createdBy?: string | null;
  updatedBy?: string | null;
  version?: number;
  roles?: UserRoleResponse[];
}

export interface BranchAssignmentRequest {
  branchId: number;
  isPrimary?: boolean;
}

export interface CreateUserRequest {
  username: string;
  email: string;
  firstName: string;
  lastName: string;
  password?: string;
  phoneNumber?: string;
  roleIds?: number[];
  profileImageUrl?: string;
  branchId?: number;
  departmentId?: number;
  branchAssignments?: BranchAssignmentRequest[];
}

export interface UpdateUserRequest {
  email?: string;
  firstName?: string;
  lastName?: string;
  phoneNumber?: string;
  roleIds?: number[];
  profileImageUrl?: string;
  branchId?: number;
  departmentId?: number;
  branchAssignments?: BranchAssignmentRequest[];
}

export interface GetUsersParams {
  page?: number;
  size?: number;
  sort?: string;
  search?: string;
  status?: UserStatus;
  branchId?: number;
  departmentId?: number;
}

/**
 * User API endpoints with RTK Query caching and invalidation.
 */
export const userApi = api.injectEndpoints({
  endpoints: (build) => ({
    getUsers: build.query<PageResponse<UserListResponse>, GetUsersParams | void>({
      query: (params) => ({
        url: "/identity/users",
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["User"],
    }),

    getUser: build.query<User, number>({
      query: (userId) => ({
        url: `/identity/users/${userId}`,
        method: "GET",
      }),
      providesTags: (_result, _error, userId) => [{ type: "User", id: userId }],
    }),

    createUser: build.mutation<User, CreateUserRequest>({
      query: (body) => ({
        url: "/identity/users",
        method: "POST",
        data: body,
      }),
      invalidatesTags: ["User"],
    }),

    updateUser: build.mutation<User, { userId: number; data: UpdateUserRequest }>({
      query: ({ userId, data }) => ({
        url: `/identity/users/${userId}`,
        method: "PUT",
        data,
      }),
      invalidatesTags: (_result, _error, { userId }) => [
        { type: "User", id: userId },
        "User",
        { type: "UserBranch", id: userId },
        "UserBranch",
      ],
    }),

    activateUser: build.mutation<User, number>({
      query: (userId) => ({
        url: `/identity/users/${userId}/activate`,
        method: "POST",
      }),
      invalidatesTags: (_result, _error, userId) => [
        { type: "User", id: userId },
        "User",
      ],
    }),

    deactivateUser: build.mutation<User, number>({
      query: (userId) => ({
        url: `/identity/users/${userId}/deactivate`,
        method: "POST",
      }),
      invalidatesTags: (_result, _error, userId) => [
        { type: "User", id: userId },
        "User",
      ],
    }),

    deleteUser: build.mutation<void, number>({
      query: (userId) => ({
        url: `/identity/users/${userId}`,
        method: "DELETE",
      }),
      invalidatesTags: ["User"],
    }),
  }),
});

export const {
  useGetUsersQuery,
  useGetUserQuery,
  useCreateUserMutation,
  useUpdateUserMutation,
  useActivateUserMutation,
  useDeactivateUserMutation,
  useDeleteUserMutation,
} = userApi;
