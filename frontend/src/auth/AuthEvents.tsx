import { useSessionEndedListener } from './useAuth'

/** Invisible: wires "session ended" from the API client into the app's state. Mounted once in AppProviders. */
export function AuthEvents() {
  useSessionEndedListener()
  return null
}