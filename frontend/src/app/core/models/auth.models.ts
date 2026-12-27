export type Role = 'ADMIN' | 'MANAGER' | 'EMPLOYEE' | 'COURIER' | 'CASHIER';

const HOME_ROUTES: Partial<Record<Role, string>> = { COURIER: '/deliveries', CASHIER: '/pos' };

/** First page of a role, after the login and instead of a page it may not open. Most have the dashboard. */
export function homeRoute(role: Role | null): string {
  return (role && HOME_ROUTES[role]) ?? '/dashboard';
}

export interface LoginRequest {
  email: string;
  password: string;
}

/** Body of POST /api/auth/change-password (the API answers 204 without a body). */
export interface ChangePasswordPayload {
  currentPassword: string;
  newPassword: string;
}

/** Response of POST /api/auth/login (expiresIn is in seconds). */
export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  email: string;
  role: Role;
}

/** Response of GET /api/auth/me. */
export interface UserProfile {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  phone: string | null;
  role: Role;
  status: string;
  /** A manager or an administrator chose his PIN of the cash register (D54). */
  posPinSet: boolean;
}

/** What the browser keeps between page reloads. */
export interface AuthSession {
  accessToken: string;
  email: string;
  role: Role;
  /** Expiration instant, in milliseconds since the epoch. */
  expiresAt: number;
}
