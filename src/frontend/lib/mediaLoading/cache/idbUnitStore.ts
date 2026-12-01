import type { Cluster } from '../../../api/map'
import type { CacheUsage } from './usageFormat'
import { digest, randomId, type Rep, type UnitIdentity } from './unitKey'

interface Unit extends Omit<UnitIdentity, 'kind'> {
  kind?: 'unit' | 'faceCrop'
  incarnation: string
  accessedAt: number
  bytes: number
  sizes: Partial<Record<Rep, number>>
  reservations: Record<string, number>
  uncacheable: Rep[]
}
export interface MapTile {
  kind: 'mapTile'
  unitKey: string
  namespaceKey: string
  mapVersion: string
  tileId: string
  precisionBits: number
  x: number
  y: number
  clusters: Cluster[]
  fetchedAt: number
  accessedAt: number
  bytes: number
}
type Entry = Unit | MapTile
interface Totals {
  bytes: number
  faceCrops: number
  units: number
  mapTiles: number
  tileBytes: number
}
export const mapTileKey = (ns: string, version: string, id: string) =>
  digest([ns, 'map', version, id].join('\n'))
export interface Writer {
  unitKey: string
  incarnation: string
  rep: Rep
  id: string
}
const stores = ['units', 'reps', 'meta']
const overhead = 256
const reps: Rep[] = ['thumbnail', 'tiny', 'preview']

function result<T>(request: IDBRequest<T>): Promise<T> {
  return new Promise((resolve, reject) => {
    request.onsuccess = () => resolve(request.result)
    request.onerror = () => reject(request.error)
  })
}
export class IdbUnitStore {
  private database?: Promise<IDBDatabase>
  private memoryTiles = new Map<string, MapTile>()
  private reportedFailure = false
  private lastAccess = 0
  private accessedAt() {
    this.lastAccess = Math.max(Date.now() * 1024, this.lastAccess + 1)
    return this.lastAccess
  }
  private touches = new Map<string, number>()
  private timer?: ReturnType<typeof setTimeout>
  constructor(
    private readonly budget: () => number,
    private readonly name = 'momento-media-cache'
  ) {
    this.snapshot = { bytes: 0, mediaItems: 0, faceCrops: 0, mapTiles: 0, budgetBytes: budget() }
    if (typeof BroadcastChannel !== 'undefined') {
      this.channel = new BroadcastChannel('momento.mediaCache')
      this.channel.onmessage = (event) => {
        if (event.data === 'usage-changed') {
          this.memoryTiles.clear()
          void this.refreshUsage()
        }
      }
    }
  }
  private channel?: BroadcastChannel
  private snapshot: CacheUsage
  private listeners = new Set<() => void>()
  private usageTimer?: ReturnType<typeof setTimeout>
  private totals = new WeakMap<IDBTransaction, Totals>()
  readonly usageSnapshot = () => this.snapshot
  readonly subscribe = (listener: () => void) => {
    this.listeners.add(listener)
    void this.refreshUsage()
    return () => {
      this.listeners.delete(listener)
    }
  }
  private publish(totals: Totals) {
    this.snapshot = {
      bytes: totals.bytes,
      mediaItems: totals.units,
      mapTiles: totals.mapTiles,
      faceCrops: totals.faceCrops,
      budgetBytes: this.budget(),
    }
    for (const listener of this.listeners) listener()
  }
  private async refreshUsage() {
    const totals = await this.transaction('readonly', (tx) => this.readTotals(tx), undefined)
    if (totals) this.publish(totals)
  }
  private async readTotals(tx: IDBTransaction): Promise<Totals> {
    const saved = await result(tx.objectStore('meta').get('totals'))
    if (saved?.faceCrops !== undefined) return saved
    const totals: Totals = { bytes: 0, units: 0, faceCrops: 0, mapTiles: 0, tileBytes: 0 }
    if (!saved) return totals
    let cursor = await result(tx.objectStore('units').openCursor())
    while (cursor) {
      const entry: Entry = cursor.value
      totals.bytes += entry.bytes
      if (entry.kind === 'mapTile') {
        totals.mapTiles++
        totals.tileBytes += entry.bytes
      } else if (entry.kind === 'faceCrop') totals.faceCrops++
      else totals.units++
      const request = cursor.request as IDBRequest<IDBCursorWithValue | null>
      cursor.continue()
      cursor = await result(request)
    }
    return totals
  }
  private open() {
    return (this.database ??= new Promise<IDBDatabase>((resolve, reject) => {
      const request = indexedDB.open(this.name, 1)
      request.onerror = () => reject(request.error)
      request.onupgradeneeded = () => {
        const db = request.result
        const units = db.createObjectStore('units', { keyPath: 'unitKey' })
        units.createIndex('byAccess', 'accessedAt')
        units.createIndex('byNamespace', 'namespaceKey')
        db.createObjectStore('reps', { keyPath: ['unitKey', 'rep'] })
        db.createObjectStore('meta')
      }
      request.onsuccess = () => {
        const db = request.result
        db.onversionchange = () => {
          db.close()
          this.database = undefined
        }
        const rebuild = db.transaction(stores, 'readwrite')
        const meta = rebuild.objectStore('meta')
        const lookup = meta.get('totals')
        lookup.onsuccess = () => {
          if (lookup.result && lookup.result.faceCrops === undefined) {
            void this.readTotals(rebuild)
              .then((totals) => meta.put(totals, 'totals'))
              .catch(() => rebuild.abort())
          }
        }
        rebuild.oncomplete = () => resolve(db)
        rebuild.onabort = () => {
          db.close()
          reject(rebuild.error)
        }
      }
    }))
  }
  private async transaction<T>(
    mode: IDBTransactionMode,
    work: (tx: IDBTransaction) => Promise<T>,
    fallback: T,
    immediate = false
  ): Promise<T> {
    try {
      const tx = (await this.open()).transaction(stores, mode)
      const done = new Promise<void>((resolve, reject) => {
        tx.oncomplete = () => resolve()
        tx.onabort = tx.onerror = () => reject(tx.error)
      })
      const [value] = await Promise.all([
        (async () => {
          if (mode === 'readwrite') this.totals.set(tx, await this.readTotals(tx))
          const value = await work(tx)
          const totals = this.totals.get(tx)
          if (totals?.bytes) tx.objectStore('meta').put(totals, 'totals')
          else if (totals) tx.objectStore('meta').delete('totals')
          return value
        })().catch((error) => {
          try {
            tx.abort()
          } catch {
            /* Already closed. */
          }
          throw error
        }),
        done,
      ])
      if (mode === 'readwrite') {
        const notify = () => {
          this.usageTimer = undefined
          this.channel?.postMessage('usage-changed')
          void this.refreshUsage()
        }
        if (immediate) {
          clearTimeout(this.usageTimer)
          this.usageTimer = undefined
          this.publish(this.totals.get(tx)!)
          this.channel?.postMessage('usage-changed')
        } else this.usageTimer ??= setTimeout(notify, 250)
      }
      return value
    } catch (error) {
      if (!this.reportedFailure) console.debug('Media cache unavailable', error)
      this.reportedFailure = true
      return fallback
    }
  }
  touch(key: string) {
    this.touches.set(key, this.accessedAt())
    this.timer ??= setTimeout(() => {
      this.timer = undefined
      void this.flush()
    }, 5000)
  }
  private async applyTouches(tx: IDBTransaction) {
    const touches = [...this.touches]
    this.touches.clear()
    const units = tx.objectStore('units')
    for (const [key, time] of touches) {
      const unit: Entry | undefined = await result(units.get(key))
      if (unit && time > unit.accessedAt) units.put({ ...unit, accessedAt: time })
    }
  }
  async flush() {
    if (this.touches.size)
      await this.transaction('readwrite', (tx) => this.applyTouches(tx), undefined)
  }
  async read(key: string, rep: Rep) {
    const record = await this.transaction(
      'readonly',
      (tx) => result(tx.objectStore('reps').get([key, rep])),
      undefined
    )
    if (record) this.touch(key)
    return record?.blob as Blob | undefined
  }
  usage() {
    return this.transaction('readonly', async (tx) => (await this.readTotals(tx)).bytes, 0)
  }
  private remove(tx: IDBTransaction, entry: Entry) {
    const totals = this.totals.get(tx)!
    totals.bytes -= entry.bytes
    if (entry.kind === 'mapTile') {
      totals.mapTiles--
      totals.tileBytes -= entry.bytes
    } else {
      if (entry.kind === 'faceCrop') totals.faceCrops--
      else totals.units--
      for (const rep of reps) tx.objectStore('reps').delete([entry.unitKey, rep])
    }
    this.memoryTiles.delete(entry.unitKey)
    tx.objectStore('units').delete(entry.unitKey)
    this.touches.delete(entry.unitKey)
  }
  private async trim(tx: IDBTransaction) {
    const totals = this.totals.get(tx)!
    const order = tx.objectStore('units').index('byAccess')
    if (totals.tileBytes > this.budget() / 4) {
      let cursor = await result(order.openCursor())
      while (cursor && totals.tileBytes > this.budget() / 4) {
        if (cursor.value.kind === 'mapTile') this.remove(tx, cursor.value)
        const request = cursor.request as IDBRequest<IDBCursorWithValue | null>
        cursor.continue()
        cursor = await result(request)
      }
    }
    while (totals.bytes > this.budget()) {
      const cursor = await result(order.openCursor())
      if (!cursor) break
      this.remove(tx, cursor.value)
    }
  }
  async readMapTile(namespace: string, version: string, tileId: string) {
    const key = mapTileKey(namespace, version, tileId)
    const memory = this.memoryTiles.get(key)
    return this.transaction(
      'readonly',
      async (tx) => {
        const entries = tx.objectStore('units')
        // Another tab can evict a tile before its batched usage notification arrives.
        if (memory && version !== 'legacy') {
          if (await result(entries.getKey(key))) {
            this.touch(key)
            return memory
          }
          this.memoryTiles.delete(key)
          return undefined
        }
        const tile: MapTile | undefined = await result(entries.get(key))
        if (tile) {
          this.touch(key)
          this.memoryTiles.set(key, tile)
        }
        return tile
      },
      undefined
    )
  }
  putMapTile(
    namespaceKey: string,
    mapVersion: string,
    tileId: string,
    clusters: Cluster[],
    fetchedAt: number
  ) {
    return this.transaction(
      'readwrite',
      async (tx) => {
        await this.applyTouches(tx)
        const current = await result(tx.objectStore('meta').get('version/' + namespaceKey))
        if (current !== mapVersion) return
        const units = tx.objectStore('units')
        const unitKey = mapTileKey(namespaceKey, mapVersion, tileId)
        const old = await result(units.get(unitKey))
        if (old) this.remove(tx, old)
        const bytes = new TextEncoder().encode(JSON.stringify(clusters)).length + overhead
        const [precisionBits, x, y] = tileId.split('/').map(Number) as [number, number, number]
        const tile: MapTile = {
          kind: 'mapTile',
          precisionBits,
          x,
          y,
          unitKey,
          namespaceKey,
          mapVersion,
          tileId,
          clusters,
          fetchedAt,
          bytes,
          accessedAt: this.accessedAt(),
        }
        units.put(tile)
        const totals = this.totals.get(tx)!
        totals.mapTiles++
        totals.tileBytes += bytes
        totals.bytes += bytes
        await this.trim(tx)
      },
      undefined
    )
  }
  currentMapVersion(namespace: string): Promise<string | undefined> {
    return this.transaction(
      'readonly',
      (tx) => result(tx.objectStore('meta').get('version/' + namespace)),
      undefined
    )
  }
  deleteMapTilesExcept(namespace: string, version: string, expected: string | undefined) {
    return this.transaction(
      'readwrite',
      async (tx) => {
        const meta = tx.objectStore('meta')
        const current: string | undefined = await result(meta.get('version/' + namespace))
        if (current && current !== expected) return current
        const store = tx.objectStore('units')
        const keys = await result(store.index('byNamespace').getAllKeys(namespace))
        for (const key of keys) {
          const entry: Entry = await result(store.get(key))
          if (entry.kind === 'mapTile' && entry.mapVersion !== version) this.remove(tx, entry)
        }
        meta.put(version, 'version/' + namespace)
        return version
      },
      version
    )
  }
  async resize() {
    await this.transaction(
      'readwrite',
      async (tx) => {
        await this.applyTouches(tx)
        const units = tx.objectStore('units')
        // A smaller limit also applies to individual units.
        let cursor = await result(units.openCursor())
        while (cursor) {
          const unit: Entry = cursor.value
          if (unit.kind !== 'mapTile' && unit.bytes > this.budget() / 8) {
            this.remove(tx, unit)
          }
          const request = cursor.request as IDBRequest<IDBCursorWithValue | null>
          cursor.continue()
          cursor = await result(request)
        }
        await this.trim(tx)
      },
      undefined,
      true
    )
  }
  async begin(identity: UnitIdentity, rep: Rep): Promise<Writer | undefined> {
    return this.transaction(
      'readwrite',
      async (tx) => {
        await this.applyTouches(tx)
        const units = tx.objectStore('units')
        const existing: Unit | undefined = await result(units.get(identity.unitKey))
        const unit: Unit = existing ?? {
          ...identity,
          incarnation: randomId(),
          accessedAt: 0,
          bytes: overhead,
          sizes: {},
          reservations: {},
          uncacheable: [],
        }
        if (unit.uncacheable.includes(rep) || this.budget() / 8 < overhead) return
        const id = randomId()
        unit.reservations[id] = 0
        unit.accessedAt = this.accessedAt()
        units.put(unit)
        if (!existing) {
          const totals = this.totals.get(tx)!
          if (unit.kind === 'faceCrop') totals.faceCrops++
          else totals.units++
          totals.bytes += overhead
        }
        await this.trim(tx)
        return { unitKey: unit.unitKey, incarnation: unit.incarnation, rep, id }
      },
      undefined
    )
  }
  private async update(writer: Writer, length: number, blob?: Blob) {
    await this.transaction(
      'readwrite',
      async (tx) => {
        await this.applyTouches(tx)
        const units = tx.objectStore('units')
        const unit: Unit | undefined = await result(units.get(writer.unitKey))
        if (!unit || unit.incarnation !== writer.incarnation || !(writer.id in unit.reservations))
          return
        const before = unit.bytes
        unit.bytes -= unit.reservations[writer.id]!
        delete unit.reservations[writer.id]
        if (length >= 0) {
          const previous = unit.sizes[writer.rep] ?? 0
          if (unit.bytes - previous + length > this.budget() / 8) {
            if (!unit.uncacheable.includes(writer.rep)) unit.uncacheable.push(writer.rep)
          } else if (blob) {
            tx.objectStore('reps').put({
              unitKey: unit.unitKey,
              rep: writer.rep,
              bytes: length,
              contentType: blob.type,
              blob,
            })
            unit.sizes[writer.rep] = length
            unit.bytes += length - previous
          } else {
            unit.reservations[writer.id] = Math.max(0, length - previous)
            unit.bytes += unit.reservations[writer.id]!
          }
        }
        unit.accessedAt = this.accessedAt()
        if (
          !Object.keys(unit.sizes).length &&
          !Object.keys(unit.reservations).length &&
          !unit.uncacheable.length
        ) {
          this.remove(tx, { ...unit, bytes: before })
        } else {
          units.put(unit)
          this.totals.get(tx)!.bytes += unit.bytes - before
        }
        await this.trim(tx)
      },
      undefined
    )
  }
  reserve(writer: Writer, bytes: number) {
    return this.update(writer, bytes)
  }
  commit(writer: Writer, blob: Blob) {
    return this.update(writer, blob.size, blob)
  }
  evict(writer: Writer) {
    return this.transaction(
      'readwrite',
      async (tx) => {
        const unit: Unit | undefined = await result(tx.objectStore('units').get(writer.unitKey))
        if (unit?.incarnation === writer.incarnation) this.remove(tx, unit)
      },
      undefined
    )
  }
  abort(writer: Writer) {
    return this.update(writer, -1)
  }
  async clear(namespace?: string) {
    await this.transaction(
      'readwrite',
      async (tx) => {
        const units = tx.objectStore('units')
        const keys = await result(
          namespace ? units.index('byNamespace').getAllKeys(namespace) : units.getAllKeys()
        )
        for (const key of keys) {
          const unit: Entry = await result(units.get(key))
          this.remove(tx, unit)
        }
        if (namespace) tx.objectStore('meta').delete('version/' + namespace)
        await this.trim(tx)
      },
      undefined,
      true
    )
  }
}
