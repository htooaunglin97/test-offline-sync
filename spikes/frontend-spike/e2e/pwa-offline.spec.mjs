import { test, expect } from '@playwright/test';

test('production build launches offline through the Angular service worker', async ({ page, context }) => {
  await page.goto('/');
  await expect(page.locator('h1')).toContainText('Hello, frontend-spike');

  // Wait until the service worker is activated.
  await page.waitForFunction(async () => {
    const registration = await navigator.serviceWorker.ready;
    return registration.active?.state === 'activated';
  });

  // The first load registers the worker; a reload lets it control the page if it does not already.
  if (!(await page.evaluate(() => Boolean(navigator.serviceWorker.controller)))) {
    await page.reload();
    await page.waitForFunction(() => Boolean(navigator.serviceWorker.controller));
  }

  // App-shell files must be in the service worker caches (not API responses).
  const cachedPaths = await page.evaluate(async () => {
    const paths = [];
    for (const key of await caches.keys()) {
      const cache = await caches.open(key);
      for (const request of await cache.keys()) {
        paths.push(new URL(request.url).pathname);
      }
    }
    return paths;
  });
  expect(cachedPaths.some((path) => path === '/' || path.endsWith('/index.html'))).toBe(true);
  expect(cachedPaths.some((path) => path.endsWith('.js'))).toBe(true);
  expect(cachedPaths.some((path) => path.includes('/api/'))).toBe(false);

  // Go offline and reload: the app shell must still render.
  await context.setOffline(true);
  await page.reload({ waitUntil: 'domcontentloaded' });
  await expect(page.locator('h1')).toContainText('Hello, frontend-spike');

  await context.setOffline(false);
});
