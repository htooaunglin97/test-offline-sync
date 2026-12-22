import { test, expect } from '@playwright/test';

async function openSpike(page) {
  await page.goto('/index.html');
  await page.waitForFunction(() => window.spike !== undefined);
  await page.evaluate(() => window.spike.clearAll());
}

test('atomic write commits and survives a page reload', async ({ page }) => {
  await openSpike(page);

  const result = await page.evaluate(() =>
    window.spike.atomicWrite({ id: 'work-item-1', title: 'Check pump pressure', version: 1 }),
  );
  expect(result).toBe('committed');
  expect(await page.evaluate(() => window.spike.read('work-item-1'))).toEqual({
    id: 'work-item-1',
    title: 'Check pump pressure',
    version: 1,
  });

  await page.reload();
  await page.waitForFunction(() => window.spike !== undefined);
  expect(await page.evaluate(() => window.spike.read('work-item-1'))).toEqual({
    id: 'work-item-1',
    title: 'Check pump pressure',
    version: 1,
  });
});

test('awaiting a non-IDB task lets the transaction auto-commit (TransactionInactiveError)', async ({ page }) => {
  await openSpike(page);

  const errorName = await page.evaluate(() =>
    window.spike.writeAfterNonIdbAwait({ id: 'too-late', title: 'Should not be written' }),
  );
  expect(errorName).toBe('TransactionInactiveError');
  expect(await page.evaluate(() => window.spike.read('too-late'))).toBeNull();
});

test('multiple requests in one transaction commit together', async ({ page }) => {
  await openSpike(page);

  const result = await page.evaluate(() =>
    window.spike.chainedWrite([
      { id: 'record+outbox:1', type: 'record', title: 'A' },
      { id: 'record+outbox:2', type: 'outbox', operationId: 'op-1' },
    ]),
  );
  expect(result).toBe('committed');
  const all = await page.evaluate(() => window.spike.readAll());
  expect(all).toHaveLength(2);
});
