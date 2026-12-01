/** @type {import('tailwindcss').Config} */
const systemFontStack = [
  'ui-sans-serif',
  'system-ui',
  '-apple-system',
  'BlinkMacSystemFont',
  '"SF Pro Text"',
  '"SF Pro Display"',
  '"Segoe UI"',
  'Roboto',
  '"Helvetica Neue"',
  'Arial',
  'sans-serif',
  '"Apple Color Emoji"',
  '"Segoe UI Emoji"',
]

export default {
  content: [
    './index.html',
    './*.{js,ts,jsx,tsx}',
    './{api,components,context,hooks,lib,pages,styles,utils}/**/*.{js,ts,jsx,tsx}',
  ],
  theme: {
    container: {
      center: true,
      padding: '2rem',
      screens: {
        '2xl': '1400px',
      },
    },
    extend: {
      fontFamily: {
        sans: systemFontStack,
        display: systemFontStack,
      },
      fontSize: {
        'large-title': [
          '34px',
          { lineHeight: '41px', letterSpacing: '-0.022em', fontWeight: '700' },
        ],
        title: ['28px', { lineHeight: '34px', letterSpacing: '-0.020em', fontWeight: '700' }],
        title2: ['22px', { lineHeight: '28px', letterSpacing: '-0.017em', fontWeight: '600' }],
        title3: ['20px', { lineHeight: '25px', letterSpacing: '-0.015em', fontWeight: '600' }],
        headline: ['17px', { lineHeight: '22px', letterSpacing: '-0.012em', fontWeight: '600' }],
        body: ['15px', { lineHeight: '21px', letterSpacing: '-0.008em', fontWeight: '400' }],
        callout: ['14px', { lineHeight: '20px', letterSpacing: '-0.006em', fontWeight: '400' }],
        footnote: ['13px', { lineHeight: '18px', letterSpacing: '0em', fontWeight: '400' }],
        caption: ['12px', { lineHeight: '16px', letterSpacing: '0em', fontWeight: '500' }],
        caption2: ['11px', { lineHeight: '13px', letterSpacing: '0.01em', fontWeight: '500' }],
        button: ['15px', { lineHeight: '20px', letterSpacing: '-0.008em', fontWeight: '600' }],
      },
      colors: {
        border: 'hsl(var(--border))',
        input: 'hsl(var(--input))',
        ring: 'hsl(var(--ring))',
        background: 'hsl(var(--background))',
        foreground: 'hsl(var(--foreground))',
        sidebar: 'hsl(var(--sidebar))',
        'glass-foreground': 'hsl(var(--glass-foreground))',
        'glass-secondary': 'hsl(var(--glass-secondary-foreground))',
        primary: {
          DEFAULT: 'hsl(var(--primary))',
          foreground: 'hsl(var(--primary-foreground))',
        },
        secondary: {
          DEFAULT: 'hsl(var(--secondary))',
          foreground: 'hsl(var(--secondary-foreground))',
        },
        destructive: {
          DEFAULT: 'hsl(var(--destructive))',
          foreground: 'hsl(var(--destructive-foreground))',
        },
        muted: {
          DEFAULT: 'hsl(var(--muted))',
          foreground: 'hsl(var(--muted-foreground))',
        },
        accent: {
          DEFAULT: 'hsl(var(--accent))',
          foreground: 'hsl(var(--accent-foreground))',
        },
        popover: {
          DEFAULT: 'hsl(var(--popover))',
          foreground: 'hsl(var(--popover-foreground))',
        },
        card: {
          DEFAULT: 'hsl(var(--card))',
          foreground: 'hsl(var(--card-foreground))',
        },
      },
      borderRadius: {
        tile: 'var(--radius-tile)',
        sm: 'var(--radius-sm)',
        md: 'var(--radius-md)',
        lg: 'var(--radius-lg)',
        xl: 'var(--radius-xl)',
        full: 'var(--radius-full)',
      },
      boxShadow: {
        float: 'var(--shadow-float)',
      },
      transitionDuration: {
        press: 'var(--motion-press)',
        quick: 'var(--motion-quick)',
        sheet: 'var(--motion-sheet)',
      },
      transitionTimingFunction: {
        standard: 'var(--ease-standard)',
        sheet: 'var(--ease-sheet)',
      },
      zIndex: {
        'map-chrome': '1000',
        content: '0',
        sticky: '10',
        chrome: '20',
        dock: '30',
        'nav-scrim': '35',
        nav: '40',
        viewer: '2000',
        'viewer-chrome': '2010',
        dialog: '2100',
        toast: '2200',
      },
      keyframes: {
        'accordion-down': {
          from: { height: 0 },
          to: { height: 'var(--radix-accordion-content-height)' },
        },
        'accordion-up': {
          from: { height: 'var(--radix-accordion-content-height)' },
          to: { height: 0 },
        },
        'fade-in': {
          '0%': { opacity: 0 },
          '100%': { opacity: 1 },
        },
        'slide-in': {
          '0%': { transform: 'translateY(8px)', opacity: 0 },
          '100%': { transform: 'translateY(0)', opacity: 1 },
        },
        'dock-in': {
          '0%': { transform: 'translate(-50%, 16px)', opacity: 0 },
          '100%': { transform: 'translate(-50%, 0)', opacity: 1 },
        },
      },
      animation: {
        'accordion-down': 'accordion-down 0.2s ease-out',
        'accordion-up': 'accordion-up 0.2s ease-out',
        'fade-in': 'fade-in 0.3s ease-out',
        'slide-in': 'slide-in var(--motion-sheet) var(--ease-sheet)',
        'dock-in': 'dock-in var(--motion-sheet) var(--ease-sheet)',
      },
    },
  },
  plugins: [],
}
