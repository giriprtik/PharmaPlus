import { useQueryClient } from '@tanstack/react-query'
import { App as AntApp, Modal } from 'antd'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { getLastServerActivity } from '../api/client'
import { idleState } from './session'
import { ME_KEY, endSession, useLogout } from './useAuth'

/**
 * Warns a minute before the SERVER's idle timeout. Only the user's click keeps the session alive:
 * never ping automatically (that would make the idle timeout meaningless, F53).
 */
export function IdleWarning() {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const queryClient = useQueryClient()
  const logout = useLogout()
  const [now, setNow] = useState(() => Date.now())

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [])

  const { warn, expired, secondsLeft } = idleState(now, getLastServerActivity())

  useEffect(() => {
    if (expired) {
      endSession(queryClient)                 // the server has already ended it; show the login page
      void message.info(t('idle.ended'))
    }
  }, [expired, queryClient, message, t])

  const staySignedIn = () => {
    void queryClient.refetchQueries({ queryKey: ME_KEY })   // one request = server idle timer restarts
  }

  return (
    <Modal
      open={warn}
      title={t('idle.title')}
      closable={false}
      mask={{ closable: false }}
      okText={t('idle.stay')}
      cancelText={t('idle.logout')}
      onOk={staySignedIn}
      onCancel={() => logout.mutate()}
    >
      {t('idle.body', { seconds: secondsLeft })}
    </Modal>
  )
}