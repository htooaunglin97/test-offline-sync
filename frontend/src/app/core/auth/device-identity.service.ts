import { Injectable } from '@angular/core';
import { DeviceInfo } from './auth.models';

const INSTALL_ID_STORAGE_KEY = 'fieldsync.install-id';
const APP_VERSION = '0.1.0';

/**
 * Identifies this browser installation to the backend. The install id is a random UUID kept in
 * localStorage (it is not a credential) so the same installation maps to the same active device
 * across sessions. If storage is unavailable, an in-memory id keeps the current session working.
 */
@Injectable({ providedIn: 'root' })
export class DeviceIdentityService {
  private memoryInstallId: string | null = null;

  getInstallId(): string {
    if (this.memoryInstallId) {
      return this.memoryInstallId;
    }
    let stored: string | null = null;
    try {
      stored = globalThis.localStorage?.getItem(INSTALL_ID_STORAGE_KEY) ?? null;
    } catch {
      stored = null;
    }
    const id = stored ?? this.newUuid();
    if (!stored) {
      try {
        globalThis.localStorage?.setItem(INSTALL_ID_STORAGE_KEY, id);
      } catch {
        // Storage can be disabled (private mode, policy); the in-memory id still works for this session.
      }
    }
    this.memoryInstallId = id;
    return id;
  }

  getDeviceInfo(): DeviceInfo {
    const userAgent = globalThis.navigator?.userAgent ?? '';
    const platform = detectPlatform(userAgent);
    return {
      deviceName: `${detectBrowser(userAgent)} on ${platform}`,
      platform,
      appVersion: APP_VERSION,
    };
  }

  protected newUuid(): string {
    if (typeof globalThis.crypto?.randomUUID === 'function') {
      return globalThis.crypto.randomUUID();
    }
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (char) => {
      const random = (Math.random() * 16) | 0;
      const value = char === 'x' ? random : (random & 0x3) | 0x8;
      return value.toString(16);
    });
  }
}

function detectBrowser(userAgent: string): string {
  if (/Edg\//.test(userAgent)) return 'Edge';
  if (/Firefox\//.test(userAgent)) return 'Firefox';
  if (/Chrome\//.test(userAgent)) return 'Chrome';
  if (/Safari\//.test(userAgent)) return 'Safari';
  return 'Browser';
}

function detectPlatform(userAgent: string): string {
  if (/Windows/.test(userAgent)) return 'Windows';
  if (/Android/.test(userAgent)) return 'Android';
  if (/iPhone|iPad|iPod/.test(userAgent)) return 'iOS';
  if (/Mac OS X|Macintosh/.test(userAgent)) return 'macOS';
  if (/Linux/.test(userAgent)) return 'Linux';
  return 'Unknown';
}
