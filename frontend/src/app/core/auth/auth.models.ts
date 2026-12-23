export interface User {
  id: string;
  email: string;
  displayName: string;
}

export type DeviceStatus = 'ACTIVE' | 'REVOKED';

export interface Device {
  id: string;
  name: string | null;
  platform: string | null;
  appVersion: string | null;
  status: DeviceStatus;
  createdAt: string;
  lastSeenAt: string;
  revokedAt: string | null;
}

export type WorkspaceRole = 'OWNER' | 'MEMBER';

export interface Workspace {
  id: string;
  name: string;
  ownerUserId: string;
  role: WorkspaceRole;
  createdAt: string;
  updatedAt: string;
}

export interface Member {
  userId: string;
  email: string;
  displayName: string;
  role: WorkspaceRole;
  joinedAt: string;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: User;
  device: Device;
}

export interface RefreshResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
}

export interface LoginInput {
  email: string;
  password: string;
}

export interface RegisterInput {
  email: string;
  password: string;
  displayName: string;
}

export interface DeviceInfo {
  deviceName: string;
  platform: string;
  appVersion: string;
}
