// Throwaway spike for browser IndexedDB transaction semantics.
// Not product code.

const DB_NAME = 'fieldsync-idb-spike';
const DB_VERSION = 1;
const STORE = 'records';

let dbPromise;

function getDb() {
  if (!dbPromise) {
    dbPromise = new Promise((resolve, reject) => {
      const request = indexedDB.open(DB_NAME, DB_VERSION);
      request.onupgradeneeded = () => {
        request.result.createObjectStore(STORE, { keyPath: 'id' });
      };
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
      request.onblocked = () => reject(new Error('IndexedDB upgrade blocked'));
    });
  }
  return dbPromise;
}

async function clearAll() {
  const db = await getDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE, 'readwrite');
    tx.objectStore(STORE).clear();
    tx.oncomplete = () => resolve('cleared');
    tx.onerror = () => reject(tx.error);
    tx.onabort = () => reject(tx.error);
  });
}

/** Correct pattern: issue all IDB requests, then resolve when the transaction completes. */
async function atomicWrite(record) {
  const db = await getDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE, 'readwrite');
    tx.objectStore(STORE).put(record);
    tx.oncomplete = () => resolve('committed');
    tx.onerror = () => reject(tx.error);
    tx.onabort = () => reject(tx.error);
  });
}

/** Correct multi-request pattern: several puts in one transaction commit together or not at all. */
async function chainedWrite(records) {
  const db = await getDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE, 'readwrite');
    const store = tx.objectStore(STORE);
    for (const record of records) {
      store.put(record);
    }
    tx.oncomplete = () => resolve('committed');
    tx.onerror = () => reject(tx.error);
    tx.onabort = () => reject(tx.error);
  });
}

/**
 * Bug pattern: start a transaction, await an unrelated task, then try to use the transaction.
 * The transaction auto-commits while the timer is pending, so store.put throws
 * TransactionInactiveError and nothing is written.
 */
async function writeAfterNonIdbAwait(record) {
  const db = await getDb();
  const tx = db.transaction(STORE, 'readwrite');
  const store = tx.objectStore(STORE);
  try {
    await new Promise((resolve) => setTimeout(resolve, 25));
    store.put(record);
    return 'unexpected-success';
  } catch (error) {
    return error?.name ?? String(error);
  }
}

async function read(id) {
  const db = await getDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE, 'readonly');
    const request = tx.objectStore(STORE).get(id);
    request.onsuccess = () => resolve(request.result ?? null);
    request.onerror = () => reject(request.error);
  });
}

async function readAll() {
  const db = await getDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE, 'readonly');
    const request = tx.objectStore(STORE).getAll();
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

window.spike = {
  clearAll,
  atomicWrite,
  chainedWrite,
  writeAfterNonIdbAwait,
  read,
  readAll,
};

getDb()
  .then(() => {
    document.getElementById('status').textContent = 'ready';
  })
  .catch((error) => {
    document.getElementById('status').textContent = `error: ${error}`;
  });
