import 'fake-indexeddb/auto'
import { Blob } from 'node:buffer'
import { expect, it, vi } from 'vitest'
import { IdbUnitStore } from '../../../../../src/frontend/lib/mediaLoading/cache/idbUnitStore'
import { unitIdentity, type Rep } from '../../../../../src/frontend/lib/mediaLoading/cache/unitKey'

it('evicts whole units by the last read of any rep, including reservations in other tabs', async () => {
  let limit = 32768
  const name = 'whole-unit-lru'
  const store = new IdbUnitStore(() => limit, name)
  const other = new IdbUnitStore(() => limit, name)
  let clock = Date.now()
  const now = vi.spyOn(Date, 'now').mockImplementation(() => ++clock)
  const unit = (mediaId: number) => unitIdentity('login', { mediaId, assetVersion: 'v' })!
  const add = async (id: number, rep: Rep) => {
    const writer = await store.begin(unit(id), rep)
    await store.commit(writer!, new Blob([new Uint8Array(300)]) as globalThis.Blob)
  }
  try {
    for (let id = 1; id <= 10; id++) {
      await add(id, 'thumbnail')
      await add(id, 'preview')
    }
    const late = await other.begin(unit(2), 'tiny')
    await other.reserve(late!, 64)
    for (const id of [1, 3, 4, 5, 6, 7, 8, 9, 10]) await store.read(unit(id).unitKey, 'thumbnail')
    limit = 8000
    await store.resize()
    expect(await store.read(unit(2).unitKey, 'preview')).toBeUndefined()
    expect(await store.read(unit(2).unitKey, 'thumbnail')).toBeUndefined()
    await other.commit(late!, new Blob(['late']) as globalThis.Blob)
    expect(await store.read(unit(2).unitKey, 'tiny')).toBeUndefined()
    expect((await store.read(unit(1).unitKey, 'preview'))?.size).toBe(300)
    expect(await other.usage()).toBe(9 * (256 + 600))
    await store.clear()
    expect(await store.usage()).toBe(0)
    const open = indexedDB.open(name)
    const db = await new Promise<IDBDatabase>((resolve, reject) => {
      open.onsuccess = () => resolve(open.result)
      open.onerror = () => reject(open.error)
    })
    const tx = db.transaction(['meta', 'units', 'reps'])
    const counts = await Promise.all(
      ['meta', 'units', 'reps'].map(
        (name) =>
          new Promise<number>((resolve) => {
            const count = tx.objectStore(name).count()
            count.onsuccess = () => resolve(count.result)
          })
      )
    )
    db.close()
    expect(counts).toEqual([0, 0, 0])
  } finally {
    now.mockRestore()
  }
})

it('remembers an oversized rep without losing a partial unit', async () => {
  const store = new IdbUnitStore(() => 8192, 'oversize')
  const unit = unitIdentity('a', { mediaId: 3, assetVersion: 'hash.1' })!
  const thumb = await store.begin(unit, 'thumbnail')
  await store.commit(thumb!, new Blob(['tiny']) as globalThis.Blob)
  const preview = await store.begin(unit, 'preview')
  await store.reserve(preview!, 2048)
  expect(await store.begin(unit, 'preview')).toBeUndefined()
  expect((await store.read(unit.unitKey, 'thumbnail'))?.size).toBe(4)
})

it.each(['old tile', 'old unit', 'touched tile'])('evicts by shared recency: %s', async (order) => {
  const cache = new IdbUnitStore(() => 8192, order)
  await cache.deleteMapTilesExcept('login', 'v', undefined)
  const tile = () => cache.putMapTile('login', 'v', '10/1/1', [], Date.now())
  const readTile = () => cache.readMapTile('login', 'v', '10/1/1')
  const unit = (id: number) => unitIdentity('login', { mediaId: id, assetVersion: '1' })!
  const commit = async (id: number) => {
    const writer = await cache.begin(unit(id), 'tiny')
    await cache.commit(writer!, new Blob([new Uint8Array(744)]) as globalThis.Blob)
  }
  if (order !== 'old unit') await tile()
  for (let id = 1; id <= 7; id++) await commit(id)
  if (order === 'touched tile') await readTile()
  await commit(8)
  if (order === 'old unit') await tile()
  expect(!!(await readTile())).toBe(order !== 'old tile')
  expect(!!(await cache.read(unit(1).unitKey, 'tiny'))).toBe(order === 'old tile')
  expect(!!(await cache.read(unit(8).unitKey, 'tiny'))).toBe(true)
})
it('limits map entries to one quarter and leaves media intact', async () => {
  const cache = new IdbUnitStore(() => 4096, 'tile guard')
  const unit = unitIdentity('guard', { mediaId: 1, assetVersion: 'v' })!
  await cache.commit((await cache.begin(unit, 'tiny'))!, new Blob(['a']) as globalThis.Blob)
  await cache.deleteMapTilesExcept('guard', 'v', undefined)
  for (let i = 0; i < 4; i++) await cache.putMapTile('guard', 'v', '10/0/' + i, [], Date.now())
  expect(await cache.readMapTile('guard', 'v', '10/0/0')).toBeUndefined()
  expect(await cache.readMapTile('guard', 'v', '10/0/1')).toBeDefined()
  expect((await cache.read(unit.unitKey, 'tiny'))?.size).toBe(1)
})

it('recounts a version-one database with totals from before face crops on its first open', async () => {
  const name = 'version-one-counts'
  const cache = new IdbUnitStore(() => 8192, name)
  const unit = unitIdentity('imported', { mediaId: 1, assetVersion: 'v' })!
  await cache.commit((await cache.begin(unit, 'tiny'))!, new Blob(['tiny']) as globalThis.Blob)
  const open = indexedDB.open(name, 1)
  const db = await new Promise<IDBDatabase>((resolve) => {
    open.onsuccess = () => resolve(open.result)
  })
  try {
    const tx = db.transaction('meta', 'readwrite')
    tx.objectStore('meta').put({ bytes: 260, units: 1, mapTiles: 0, tileBytes: 0 }, 'totals')
    await new Promise<void>((resolve) => {
      tx.oncomplete = () => resolve()
    })
    const reopened = new IdbUnitStore(() => 8192, name)
    expect(await reopened.usage()).toBe(260)
    const totals = db.transaction('meta').objectStore('meta').get('totals')
    expect(
      await new Promise((resolve) => {
        totals.onsuccess = () => resolve(totals.result)
      })
    ).toEqual({ bytes: 260, units: 1, faceCrops: 0, mapTiles: 0, tileBytes: 0 })
    expect(db.version).toBe(1)
  } finally {
    db.close()
  }
})

it('accounts for face crops in evictions and namespace clears', async () => {
  const cache = new IdbUnitStore(() => 8192, 'face-counts')
  for (const ns of ['loginA', 'loginB']) {
    const face = unitIdentity(ns, { faceId: 1, cropVersion: 'A' })!
    const writer = (await cache.begin(face, 'thumbnail'))!
    await cache.commit(writer, new Blob(['face']) as globalThis.Blob)
    expect((await cache.read(face.unitKey, 'thumbnail'))?.size).toBe(4)
  }
  const waitCount = (n: number) => vi.waitFor(() => expect(cache.usageSnapshot().faceCrops).toBe(n))
  await waitCount(2)
  const ticket = (await cache.begin(
    unitIdentity('loginA', { faceId: 1, cropVersion: 'A' })!,
    'thumbnail'
  ))!
  await cache.evict(ticket)
  await waitCount(1)
  await cache.clear('loginB')
  await waitCount(0)
  expect(await cache.usage()).toBe(0)
})
