import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: './tests',
  fullyParallel: false,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: 'http://127.0.0.1:4310',
    channel: 'chrome',
    headless: true,
  },
  webServer: {
    command: 'python3 -m http.server 4310 --bind 127.0.0.1',
    url: 'http://127.0.0.1:4310/index.html',
    reuseExistingServer: true,
  },
});
