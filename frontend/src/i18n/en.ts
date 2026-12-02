/**
 * English UI text. EVERY user-visible string lives in a file like this, never inline in components.
 * Nepali comes later as ne.ts with exactly the same keys (typed as Messages, so a missing key won't compile).
 */
const en = {
    app: {
      name: 'PharmaPlus',
    },
    backend: {
      label: 'Backend',
      checking: 'Checking…',
      up: 'Online',
      down: 'Offline',
    },
  }
  
  export type Messages = typeof en;
  export default en