import { Flex, Tag, Typography } from 'antd'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'

type BackendState = 'checking' | 'up' | 'down'

const TAG_COLOR: Record<BackendState, string> = { checking: 'default', up: 'success', down: 'error' }

/** Temporary home page: proves theme + i18n + proxy. Replaced by routing in File 7. */
export default function App() {
  const { t } = useTranslation()
  const [backend, setBackend] = useState<BackendState>('checking')

  useEffect(() => {
    fetch('/actuator/health')
      .then((response) => response.json())
      .then((body: { status?: string }) => setBackend(body.status === 'UP' ? 'up' : 'down'))
      .catch(() => setBackend('down'))
  }, [])

  return (
    <Flex vertical align="center" justify="center" gap="small" style={{ minHeight: '100vh' }}>
      <Typography.Title>{t('app.name')}</Typography.Title>
      <Tag color={TAG_COLOR[backend]}>
        {t('backend.label')}: {t(`backend.${backend}`)}
      </Tag>
    </Flex>
  )
}