import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import GlassSurface from '../../../../src/frontend/components/ui/GlassSurface'

describe('GlassSurface', () => {
  afterEach(cleanup)

  it('renders the requested landmark element and children', () => {
    render(
      <GlassSurface material="chrome" as="header" aria-label="Toolbar">
        <span>Controls</span>
      </GlassSurface>
    )

    const header = screen.getByRole('banner', { name: 'Toolbar' })
    expect(header.tagName).toBe('HEADER')
    expect(screen.getByText('Controls')).toBeTruthy()
  })

  it('defaults to a div element for thick surfaces', () => {
    render(
      <GlassSurface material="thick" role="dialog" aria-label="Sheet">
        <span>Sheet body</span>
      </GlassSurface>
    )

    const dialog = screen.getByRole('dialog', { name: 'Sheet' })
    expect(dialog.tagName).toBe('DIV')
  })
})
