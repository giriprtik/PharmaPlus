import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'
import en from './en'

/** Languages the UI can show. Add 'ne' together with ne.ts. */
export const SUPPORTED_LANGUAGES = ['en'] as const

void i18n.use(initReactI18next).init({
  resources: { en: { common: en } },
  lng: 'en',
  fallbackLng: 'en',
  defaultNS: 'common',
  interpolation: { escapeValue: false },   // React already escapes output
})

export default i18n