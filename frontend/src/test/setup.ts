import '../i18n'
import { cleanup } from '@testing-library/react'
import { afterEach } from 'vitest'
import { configure } from '@testing-library/react'

// The suite runs ~33 files in parallel; under that load a mocked fetch + antd render can take >1 s.
configure({ asyncUtilTimeout: 3000 })

// Unmount whatever a test rendered, so the next test starts with an empty page.
afterEach(() => cleanup())

// Ant Design reads window.matchMedia (responsive layout); jsdom doesn't implement it.
Object.defineProperty(window, 'matchMedia', {
  writable: true,
  value: (query: string) => ({
    matches: false,
    media: query,
    onchange: null,
    addListener: () => undefined,
    removeListener: () => undefined,
    addEventListener: () => undefined,
    removeEventListener: () => undefined,
    dispatchEvent: () => false,
  }),
})

// Ant Design's TextArea and Modal watch element sizes; jsdom has no ResizeObserver.
class ResizeObserverStub {
    observe() { /* no layout in jsdom */ }
    unobserve() { /* no layout in jsdom */ }
    disconnect() { /* no layout in jsdom */ }
  }
  globalThis.ResizeObserver ??= ResizeObserverStub as unknown as typeof ResizeObserver