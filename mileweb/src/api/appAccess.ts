import { request } from "./auth";

export type AppStatus = "ENABLED" | "DISABLED";
export type AuthType = "PASSWORD" | "OTP" | "LARK" | "TUJI";
export type IdentityType = "USERNAME" | "EMAIL" | "PHONE" | "OPEN_ID";

interface AppDetails {
  name: string;
  description: string | null;
}

export interface AccessApp extends AppDetails {
  id: number | string;
  appCode: string;
  status: AppStatus;
  builtin: boolean;
  bound: boolean;
  sessionVersion?: number;
  createTime: string | null;
  updateTime: string | null;
}

export interface LoginPolicyFields {
  code: string;
  name: string;
  authType: AuthType;
  identityType: IdentityType;
  accessTokenTtl: number;
  refreshTokenTtl: number;
  status: AppStatus;
}

export interface LoginPolicy extends LoginPolicyFields {
  configurable: boolean;
}

const scope = "adminApi";
const base = "/auth/app";

export const appAccessApi = {
  page: (pageNo: number, pageSize: number) =>
    request<{ list: AccessApp[]; total: number }>({
      scope,
      path: base + "/page",
      query: { pageNo, pageSize },
    }),
  get: (id: AccessApp["id"]) =>
    request<AccessApp>({
      scope,
      path: base + "/get",
      query: { id },
    }),
  create: (body: AppDetails & { appCode: string }) =>
    request<AccessApp["id"]>({
      scope,
      path: base + "/create",
      method: "POST",
      body,
    }),
  update: (body: AppDetails & { id: AccessApp["id"] }) =>
    request<boolean>({ scope, path: base + "/update", method: "POST", body }),
  updateStatus: (id: AccessApp["id"], status: AppStatus) =>
    request<boolean>({
      scope,
      path: base + "/updateStatus",
      method: "POST",
      body: { id, status },
    }),
  loginPolicies: (appId: AccessApp["id"]) =>
    request<LoginPolicy[]>({
      scope,
      path: base + "/loginPolicies",
      query: { appId },
    }),
  saveLoginPolicy: (appId: AccessApp["id"], fields: LoginPolicyFields) =>
    request<boolean>({
      scope,
      path: base + "/loginPolicy",
      method: "POST",
      body: { appId, ...fields },
    }),
};
