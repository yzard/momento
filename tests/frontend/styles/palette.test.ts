import { readFileSync } from 'node:fs'
import { URL as FileURL } from 'node:url'
const css = readFileSync(
  new FileURL('../../../src/frontend/styles/index.css', import.meta.url),
  'utf8'
)
import { describe, expect, it } from 'vitest'

const neutral = [
  'background',
  'foreground',
  'card',
  'card-foreground',
  'popover',
  'popover-foreground',
  'primary',
  'primary-foreground',
  'secondary',
  'secondary-foreground',
  'muted',
  'muted-foreground',
  'accent',
  'accent-foreground',
  'border',
  'input',
  'ring',
  'glass-fill',
  'glass-foreground',
  'glass-secondary-foreground',
  'glass-edge',
  'scrim-media',
  'separator',
]

function luminance(lightness: number) {
  const channel = lightness / 100
  return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4
}

function contrastRatio(firstLightness: number, secondLightness: number) {
  const first = luminance(firstLightness)
  const second = luminance(secondLightness)
  return (Math.max(first, second) + 0.05) / (Math.min(first, second) + 0.05)
}

function compositeLightness(fillLightness: number, alpha: number, backdropLightness: number) {
  return fillLightness * alpha + backdropLightness * (1 - alpha)
}

describe.each([':root', '.dark'])('%s interface palette', (selector) => {
  const block = css.slice(css.indexOf(`${selector} {`)).split('}')[0] ?? ''
  const tokens = Object.fromEntries(
    [...block.matchAll(/--([\w-]+):\s*([\d.]+)\s+([\d.]+)%\s+([\d.]+)%/g)].map((m) => [
      m[1],
      [Number(m[2]), Number(m[3]), Number(m[4])],
    ])
  )
  const alphas = Object.fromEntries(
    [...block.matchAll(/--([\w-]+-alpha):\s*([\d.]+)\s*;/g)].map((m) => [m[1], Number(m[2])])
  )

  it('blends both header tints into the page and keeps text legible over bright photos', () => {
    const headerTints = [
      ...css.matchAll(
        /\.glass-header::before\s*\{[^}]*?--header-tint:\s*hsl\(var\(--([\w-]+)\)\s*\/\s*var\(--([\w-]+)\)\)/g
      ),
    ]
    expect(headerTints).toHaveLength(2)
    const background = tokens.background![2]
    for (const [, fillToken, alphaToken] of headerTints) {
      const fill = tokens[fillToken!]![2]
      const alpha = alphas[alphaToken!]!
      expect(compositeLightness(fill, alpha, background)).toBeCloseTo(background)
      const overWhite = compositeLightness(fill, alpha, 100)
      for (const foreground of ['foreground', 'glass-foreground']) {
        expect(contrastRatio(tokens[foreground]![2], overWhite)).toBeGreaterThanOrEqual(4.5)
      }
    }
  })

  it('keeps the floating material constant and legible over photos and pages', () => {
    if (selector === '.dark') {
      expect(block).not.toMatch(/--(?:viewer|floating)-/)
      return
    }
    const fill = tokens['floating-glass-fill']![2]
    const alpha = alphas['floating-glass-fill-alpha']!
    const white = tokens['floating-foreground']![2]
    expect(Math.abs(compositeLightness(fill, alpha, 0) * 2.55 - 33)).toBeLessThan(3)
    const surface = compositeLightness(fill, alpha, 100)
    expect(contrastRatio(white, surface)).toBeGreaterThanOrEqual(7)
    expect(
      contrastRatio(
        compositeLightness(white, alphas['floating-secondary-foreground-alpha']!, surface),
        surface
      )
    ).toBeGreaterThanOrEqual(4.5)
    expect(tokens['floating-glass-solid']).toEqual([0, 0, 13])
  })

  it('keeps interface colors achromatic and the canvas black or white', () => {
    for (const name of neutral) {
      expect(tokens[name], name).toBeDefined()
      expect(tokens[name]?.[1], name).toBe(0)
    }
    expect(tokens.background?.[2]).toBe(selector === '.dark' ? 0 : 100)
  })

  it.each([
    ['foreground', 'background'],
    ['card-foreground', 'card'],
    ['popover-foreground', 'popover'],
    ['primary-foreground', 'primary'],
    ['secondary-foreground', 'secondary'],
    ['muted-foreground', 'background'],
  ])('keeps %s readable against %s', (foreground, background) => {
    expect(
      contrastRatio(tokens[foreground]?.[2] ?? NaN, tokens[background]?.[2] ?? NaN)
    ).toBeGreaterThanOrEqual(4.5)
  })

  it.each([
    ['glass-fill-alpha', 0],
    ['glass-fill-alpha', 100],
    ['glass-thick-alpha', 0],
    ['glass-thick-alpha', 100],
    ['glass-solid-alpha', 0],
    ['glass-solid-alpha', 100],
  ])('keeps glass text readable over %s composited on %i%% backdrop', (alphaToken, backdrop) => {
    const fillLightness = tokens['glass-fill']?.[2] ?? NaN
    const alpha = alphas[alphaToken] ?? NaN
    const composited = compositeLightness(fillLightness, alpha, backdrop)

    expect(
      contrastRatio(tokens['glass-foreground']?.[2] ?? NaN, composited)
    ).toBeGreaterThanOrEqual(4.5)
    expect(
      contrastRatio(tokens['glass-secondary-foreground']?.[2] ?? NaN, composited)
    ).toBeGreaterThanOrEqual(4.5)
  })
})
