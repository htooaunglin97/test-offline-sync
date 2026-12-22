import { defineConfig } from '@playwright/test';

// Spins up the production build with a plain static server (localhost is a secure context,
// so the Angular service worker can register) and checks offline app-shell launch.
export default defineConfig({
  testDir: './e2e',
  fullyParallel: false,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: 'http://127.0.0.1:4300',
    channel: 'chrome',
    headless: true,
  },
  webServer: {
    command: 'python3 -m http.server 4300 --bind 127.0.0.1 --directory dist/frontend-spike/browser',
    url: 'http://127.0.0.1:4300/',
    reuseExistingServer: true,
  },
});
