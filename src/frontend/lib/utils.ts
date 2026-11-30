import { type ClassValue, clsx } from 'clsx'
import { extendTailwindMerge } from 'tailwind-merge'

const twMerge = extendTailwindMerge({
  extend: {
    classGroups: {
      'font-size': [
        {
          text: [
            'large-title',
            'title',
            'title2',
            'title3',
            'headline',
            'body',
            'callout',
            'footnote',
            'caption',
            'caption2',
            'button',
          ],
        },
      ],
      rounded: [{ rounded: ['tile'] }],
      shadow: [{ shadow: ['float'] }],
    },
  },
})

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}
