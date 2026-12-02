import { Breadcrumb, type BreadcrumbProps, Flex, Typography } from 'antd'
import type { ReactNode } from 'react'

/** Page heading: optional breadcrumb, title, and actions on the right. */
export function PageTitle({ title, extra, breadcrumb }: {
  title: ReactNode
  extra?: ReactNode
  breadcrumb?: BreadcrumbProps['items']
}) {
  return (
    <div style={{ marginBottom: 16 }}>
      {breadcrumb && <Breadcrumb items={breadcrumb} style={{ marginBottom: 8 }} />}
      <Flex justify="space-between" align="center" gap="middle" wrap>
        <Typography.Title level={2} style={{ margin: 0 }}>{title}</Typography.Title>
        {extra}
      </Flex>
    </div>
  )
}