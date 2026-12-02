import type { ThemeConfig } from 'antd'

/**
 * PharmaPlus look. Change brand colours here only, never in components.
 * Devanagari fallback font included so Nepali text renders well once added.
 */
export const theme: ThemeConfig = {
  token: {
    colorPrimary: '#0f766e',
    borderRadius: 6,
    fontFamily: "system-ui, -apple-system, 'Segoe UI', Roboto, 'Noto Sans Devanagari', sans-serif",
  },
}