import { App as AntApp, ConfigProvider } from 'antd'
import enUS from 'antd/locale/en_US'
import type { ReactNode } from 'react'
import { theme } from '../theme'

/**
 * What every screen needs: the theme, Ant Design's own texts (pagination, date pickers...) in the
 * right language, and the context for message/notification/modal hooks.
 * Ant locale follows the i18n language once Nepali exists.
 */
export function AppProviders({ children }: { children: ReactNode }) {
  return (
    <ConfigProvider theme={theme} locale={enUS}>
      <AntApp>{children}</AntApp>
    </ConfigProvider>
  )
}