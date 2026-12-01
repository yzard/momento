import { expect, it, vi } from 'vitest'
import { mediaApi } from '../../../../src/frontend/api/media'
import * as session from '../../../../src/frontend/lib/mediaLoading/loadSession'

it('opens implicitly on the first miss and ends only an open session', () => {
  const begin = vi.spyOn(mediaApi, 'beginLoadSession').mockResolvedValue(undefined)
  const end = vi.spyOn(mediaApi, 'endLoadSession').mockResolvedValue(undefined)
  session.configure(true, 400)
  session.begin()
  session.end()
  expect(begin).not.toHaveBeenCalled()
  expect(end).not.toHaveBeenCalled()
  const hint = session.headers()
  session.begin()
  expect(begin).toHaveBeenCalledWith(
    hint['Momento-Load-Session'],
    Number(hint['Momento-Load-Generation']) + 1
  )
  session.end()
  session.reset()
  expect(end).toHaveBeenCalledOnce()
  vi.restoreAllMocks()
})
