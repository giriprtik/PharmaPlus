import { QueryClientProvider } from '@tanstack/react-query'
import { App as AntApp, ConfigProvider } from 'antd'
import enUS from 'antd/locale/en_US'
import { type ReactNode, useState } from 'react'
import { AuthEvents } from '../auth/AuthEvents'
import { theme } from '../theme'
import { createQueryClient } from './queryClient'

/**
 * What every screen needs: server-state cache (TanStack Query), session-ended handling, theme,
 * Ant Design texts in the right language, and the message/notification/modal context.
 */
export function AppProviders({ children }: { children: ReactNode }) {
  const [queryClient] = useState(createQueryClient)    // one client for the app's lifetime

  return (
    <QueryClientProvider client={queryClient}>
      <AuthEvents />
      <ConfigProvider theme={theme} locale={enUS}>
        <AntApp>{children}</AntApp>
      </ConfigProvider>
    </QueryClientProvider>
  )
}