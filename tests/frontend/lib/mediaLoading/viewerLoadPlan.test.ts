import { it, expect } from 'vitest'
import { viewerLoadPlan } from '../../../../src/frontend/lib/mediaLoading/viewerLoadPlan'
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
