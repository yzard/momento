import { it, expect } from 'vitest'
import {
  viewerLoadPlan,
  viewerStripPlan,
} from '../../../../src/frontend/lib/mediaLoading/viewerLoadPlan'
it('plans forward first, excludes video previews and gates second-neighbor previews', () => {
  const items = [1, 2, 3, 4, 5].map((id) => ({ id, mediaType: id === 4 ? 'video' : 'image' }))
  const plan = viewerLoadPlan(items, 2, true, false)
  expect(plan.map((p) => p.url.replace('/api/v1/media/', ''))).toEqual([
    '3/preview',
    '3/thumbnail',
    '4/thumbnail',
    '2/thumbnail',
    '5/thumbnail',
    '1/thumbnail',
    '2/preview',
    '5/preview',
    '1/preview',
  ])
  for (const [idle, metered] of [
    [false, false],
    [true, true],
  ]) {
    expect(viewerLoadPlan(items, 2, idle!, metered!).filter((p) => p.priority === 4)).toHaveLength(
      1
    )
  }
})

it('keeps the versioned tiny window within the media list', () => {
  const ids = Array.from({ length: 60 }, (_, index) => index + 1)
  const versions = ids.map(String)
  for (const focus of [0, 30, 59]) {
    const entries = viewerStripPlan(ids, versions, focus)
    expect(entries.map((entry) => entry.ref.mediaId)).toEqual(
      ids.filter((id) => Math.abs(id - 1 - focus) <= 12)
    )
    for (const entry of entries) {
      expect(entry.ref.assetVersion).toBe(String(entry.ref.mediaId))
      expect(entry.priority).toBe(3)
      expect(entry.rep).toBe('tiny')
    }
  }
})
