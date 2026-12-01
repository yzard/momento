import { sha256 } from '@noble/hashes/sha2.js'
import { bytesToHex } from '@noble/hashes/utils.js'

export type Rep = 'thumbnail' | 'tiny' | 'preview'
export interface MediaRef {
  mediaId: number
  assetVersion?: string | null
}
export interface FaceCropRef {
  faceId: number
  cropVersion: string
}
export type AssetRef = FaceCropRef | MediaRef
export interface UnitIdentity {
  kind: 'unit' | 'faceCrop'
  unitKey: string
  namespaceKey: string
  mediaId?: number
  faceId?: number
  version: string
}
export const digest = (value: string) => bytesToHex(sha256(new TextEncoder().encode(value)))
export const namespaceKey = (origin: string, namespace: string) =>
  digest([origin, namespace].join('\n'))
export function unitIdentity(namespace: string, ref: AssetRef): UnitIdentity | null {
  if ('faceId' in ref)
    return {
      kind: 'faceCrop',
      namespaceKey: namespace,
      faceId: ref.faceId,
      version: ref.cropVersion,
      unitKey: digest([namespace, 'face', ref.faceId, ref.cropVersion].join('\n')),
    }
  if (ref.assetVersion == null) return null
  return {
    namespaceKey: namespace,
    mediaId: ref.mediaId,
    kind: 'unit',
    version: ref.assetVersion,
    unitKey: digest([namespace, ref.mediaId, ref.assetVersion].join('\n')),
  }
}
export function randomId() {
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6]! & 15) | 64
  bytes[8] = (bytes[8]! & 63) | 128
  const hex = bytesToHex(bytes)
  return [
    hex.slice(0, 8),
    hex.slice(8, 12),
    hex.slice(12, 16),
    hex.slice(16, 20),
    hex.slice(20),
  ].join('-')
}
