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
