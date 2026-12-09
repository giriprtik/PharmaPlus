import { Select } from 'antd'
import { useEffect, useState } from 'react'
import { useGenerics, useManufacturers } from './catalogApi'

export type Option = { value: number; label: string }

function useDebounced<T>(value: T, ms = 300): T {
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const handle = setTimeout(() => setDebounced(value), ms)
    return () => clearTimeout(handle)
  }, [value, ms])
  return debounced
}

/** Keep the current choice visible even when it's inactive or not on the first search page (C16). */
function withCurrent(options: Option[], current?: Option): Option[] {
  return current && !options.some((o) => o.value === current.value) ? [current, ...options] : options
}

type Props = { value?: number; onChange?: (value?: number) => void; current?: Option; disabled?: boolean }

/** New choices are active entries only; the server checks the same (REFERENCE_NOT_FOUND). */
export function ManufacturerSelect({ value, onChange, current, disabled }: Props) {
  const [text, setText] = useState('')
  const list = useManufacturers(useDebounced(text), 0, true)
  const options = withCurrent((list.data?.items ?? []).map((m) => ({ value: m.id!, label: `${m.name} (${m.code})` })), current)
  return <Select showSearch allowClear filterOption={false} onSearch={setText} value={value} onChange={onChange}
                 options={options} loading={list.isFetching} disabled={disabled} style={{ width: '100%' }} />
}

export function GenericSelect({ value, onChange, current, disabled }: Props) {
  const [text, setText] = useState('')
  const list = useGenerics(useDebounced(text), 0, true)
  const options = withCurrent((list.data?.items ?? []).map((g) => ({ value: g.id!, label: g.name ?? '' })), current)
  return <Select showSearch allowClear filterOption={false} onSearch={setText} value={value} onChange={onChange}
                 options={options} loading={list.isFetching} disabled={disabled} style={{ width: '100%' }} />
}