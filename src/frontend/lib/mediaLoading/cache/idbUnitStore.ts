import { randomId, type Rep, type UnitIdentity } from './unitKey'

interface Unit extends UnitIdentity {
  incarnation: string
  accessedAt: number
  bytes: number
  sizes: Partial<Record<Rep, number>>
  reservations: Record<string, number>
  uncacheable: Rep[]
}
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
  ) {}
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
        resolve(db)
      }
    }))
  }
  private async transaction<T>(
    mode: IDBTransactionMode,
    work: (tx: IDBTransaction) => Promise<T>,
    fallback: T
  ): Promise<T> {
    try {
      const tx = (await this.open()).transaction(stores, mode)
      const done = new Promise<void>((resolve, reject) => {
        tx.oncomplete = () => resolve()
        tx.onabort = tx.onerror = () => reject(tx.error)
      })
      const [value] = await Promise.all([
        work(tx).catch((error) => {
          try {
            tx.abort()
          } catch {
            /* Already closed. */
          }
          throw error
        }),
        done,
      ])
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
      const unit: Unit | undefined = await result(units.get(key))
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
  private async total(tx: IDBTransaction): Promise<number> {
    return (await result(tx.objectStore('meta').get('totals')))?.bytes ?? 0
  }
  usage() {
    return this.transaction('readonly', (tx) => this.total(tx), 0)
  }
  private remove(tx: IDBTransaction, unit: Unit) {
    tx.objectStore('units').delete(unit.unitKey)
    for (const rep of reps) tx.objectStore('reps').delete([unit.unitKey, rep])
    this.touches.delete(unit.unitKey)
  }
  private async trim(tx: IDBTransaction, total: number) {
    const units = tx.objectStore('units')
    while (total > this.budget()) {
      const cursor = await result(units.index('byAccess').openCursor())
      if (!cursor) break
      const unit: Unit = cursor.value
      this.remove(tx, unit)
      total -= unit.bytes
    }
    if (total) tx.objectStore('meta').put({ bytes: total }, 'totals')
    else tx.objectStore('meta').delete('totals')
  }
  async resize() {
    await this.transaction(
      'readwrite',
      async (tx) => {
        await this.applyTouches(tx)
        let total = await this.total(tx)
        const units = tx.objectStore('units')
        // A smaller limit also applies to individual units.
        let cursor = await result(units.openCursor())
        while (cursor) {
          const unit: Unit = cursor.value
          if (unit.bytes > this.budget() / 8) {
            this.remove(tx, unit)
            total -= unit.bytes
          }
          const request = cursor.request as IDBRequest<IDBCursorWithValue | null>
          cursor.continue()
          cursor = await result(request)
        }
        await this.trim(tx, total)
      },
      undefined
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
        await this.trim(tx, (await this.total(tx)) + (existing ? 0 : overhead))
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
          this.remove(tx, unit)
          unit.bytes = 0
        } else units.put(unit)
        await this.trim(tx, (await this.total(tx)) + unit.bytes - before)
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
        let total = await this.total(tx)
        for (const key of keys) {
          const unit: Unit = await result(units.get(key))
          this.remove(tx, unit)
          total -= unit.bytes
        }
        await this.trim(tx, total)
      },
      undefined
    )
  }
}
